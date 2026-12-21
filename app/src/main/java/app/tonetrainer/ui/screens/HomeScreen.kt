package app.tonetrainer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.tonetrainer.ui.components.ModeBadge
import app.tonetrainer.ui.components.QuickTile
import app.tonetrainer.ui.components.SectionTitle
import app.tonetrainer.ui.components.ToneGlyph
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tonetrainer.App
import app.tonetrainer.practice.Mode
import app.tonetrainer.practice.Tip
import app.tonetrainer.practice.Tips
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.Gap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(nav: (String) -> Unit) {
    val app = App.instance
    val v = app.prefs.version
    var counts by remember { mutableStateOf(Triple(0, 0, 0)) }
    var streak by remember { mutableIntStateOf(0) }
    var today by remember { mutableIntStateOf(0) }
    LaunchedEffect(v) {
        withContext(Dispatchers.IO) {
            counts = app.user.counts()
            streak = app.user.streak()
            today = app.user.modeSummary().values.sumOf { it[2] }
        }
    }
    val modes = listOf(Mode.WORD_TONES, Mode.SYLLABLE_CHOICE, Mode.SENTENCE, Mode.MINIMAL_PAIRS, Mode.NEUTRAL, Mode.TYPING)
    Scaffold { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            // ---- header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tons do Mandarim", style = MaterialTheme.typography.headlineMedium)
                    Text("声调练习 · treino de escuta", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { nav("settings") }) { Icon(Icons.Filled.Settings, "Configurações") }
            }
            Gap(12)

            // ---- hero: streak, today and spaced repetition
            val scheme = MaterialTheme.colorScheme
            val dark = scheme.background.luminance() < 0.3f
            val grad = if (dark) listOf(scheme.primaryContainer, Color(0xFF4A1410)) else listOf(scheme.primary, Color(0xFF7A1A14))
            val on = if (dark) scheme.onPrimaryContainer else scheme.onPrimary
            Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(Brush.linearGradient(grad))) {
                // decorative tone contours in the corner
                Row(Modifier.align(Alignment.TopEnd).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (t in 1..4) ToneGlyph(t, on.copy(alpha = 0.35f), Modifier.size(22.dp, 16.dp), stroke = 2.5.dp)
                }
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$streak", style = MaterialTheme.typography.displaySmall, color = on)
                        Text(if (streak == 1) "  dia seguido" else "  dias seguidos", style = MaterialTheme.typography.titleMedium, color = on, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Text("Hoje: $today respostas  ·  HSK 1–${app.prefs.hskLevel}", style = MaterialTheme.typography.bodyMedium, color = on.copy(alpha = 0.85f))
                    Gap(18)
                    Surface(shape = MaterialTheme.shapes.medium, color = on.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(Mode.SRS.title, style = MaterialTheme.typography.titleMedium, color = on)
                                Text(
                                    if (counts.third == 0) "Adicione palavras no dicionário"
                                    else "${counts.first} para revisar · ${counts.second} novas",
                                    style = MaterialTheme.typography.bodySmall, color = on.copy(alpha = 0.85f),
                                )
                            }
                            val due = counts.first + counts.second
                            if (due > 0) Button(
                                onClick = { nav("tips/${Mode.SRS.name}") },
                                colors = ButtonDefaults.buttonColors(containerColor = on, contentColor = grad[0]),
                            ) { Text("Revisar") }
                            else TextButton(onClick = { nav("dictionary") }, colors = ButtonDefaults.textButtonColors(contentColor = on)) { Text("Adicionar") }
                        }
                    }
                }
            }

            // ---- practice modes, two per row
            SectionTitle("Treino de escuta")
            modes.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { m -> ModeCard(m, Modifier.weight(1f).fillMaxHeight()) { nav("tips/${m.name}") } }
                    if (row.size == 1) Box(Modifier.weight(1f))
                }
            }

            if (!app.native.exists) {
                Surface(
                    onClick = { nav("settings") }, shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("声", fontSize = 28.sp, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text("Mais vozes nativas", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                            Text("Importe seu android.db (Local Audio Server do Anki) em Configurações para treinar com dezenas de falantes.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                }
            }

            // ---- other destinations
            SectionTitle("Mais")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile("Dicionário", Icons.Filled.Search, { nav("dictionary") }, Modifier.weight(1f))
                QuickTile("Estatísticas", Icons.Filled.DateRange, { nav("stats") }, Modifier.weight(1f))
                QuickTile("Dicas", Icons.Filled.Star, { nav("alltips") }, Modifier.weight(1f))
                QuickTile("Sobre", Icons.Filled.Info, { nav("about") }, Modifier.weight(1f))
            }
            Gap(24)
        }
    }
}

@Composable
private fun ModeCard(m: Mode, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            ModeBadge(m, 44.dp)
            Gap(12)
            Text(m.title, style = MaterialTheme.typography.titleSmall)
            Gap(2)
            Text(m.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, lineHeight = 17.sp)
        }
    }
}

/** Shown before a session: one or two tips relevant to the mode. */
@Composable
fun TipsScreen(mode: Mode, onStart: () -> Unit, onBack: () -> Unit) {
    val app = App.instance
    if (!app.prefs.showTips) { LaunchedEffect(Unit) { onStart() }; return }
    val tips = remember(mode) {
        val forMode = Tips.forMode(mode)
        val specific = forMode.filter { it.modes.size < Mode.entries.size }
        (specific.filter { !app.prefs.tipSeen(it.id) } + forMode.filter { !app.prefs.tipSeen(it.id) } + forMode.shuffled()).distinct()
    }
    var i by remember { mutableIntStateOf(0) }
    val tip = tips[i % tips.size]
    LaunchedEffect(tip.id) { app.prefs.markTipSeen(tip.id) }
    Scaffold(topBar = { AppBar("Antes de começar", onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModeBadge(mode, 40.dp)
                Text("  " + mode.title, style = MaterialTheme.typography.titleLarge)
            }
            Gap(16)
            TipCard(tip, highlight = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { i++ }) { Text("Outra dica") }
            }
            Gap(12)
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("Começar", style = MaterialTheme.typography.titleMedium) }
            Gap(4)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = !app.prefs.showTips, onCheckedChange = { app.prefs.showTips = !it })
                Text("Não mostrar dicas antes das sessões", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun TipCard(tip: Tip, highlight: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (highlight) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("提示 · DICA", style = MaterialTheme.typography.labelMedium, color = if (highlight) scheme.onSecondaryContainer.copy(alpha = 0.7f) else scheme.primary, letterSpacing = 1.sp)
            Gap(6)
            Text(tip.title, style = MaterialTheme.typography.titleLarge, color = if (highlight) scheme.onSecondaryContainer else scheme.onSurface)
            Gap(10)
            Text(tip.body, style = MaterialTheme.typography.bodyLarge, color = if (highlight) scheme.onSecondaryContainer else scheme.onSurface)
        }
    }
}

@Composable
fun AllTipsScreen(onBack: () -> Unit) {
    Scaffold(topBar = { AppBar("Dicas de escuta", onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Tips.all.forEach { TipCard(it) }
        }
    }
}
