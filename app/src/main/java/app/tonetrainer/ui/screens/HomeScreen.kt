package app.tonetrainer.ui.screens

import androidx.compose.foundation.clickable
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
    Scaffold(topBar = {
        AppBar("Tons do Mandarim 声调", actions = { IconButton(onClick = { nav("settings") }) { Icon(Icons.Filled.Settings, "Configurações") } })
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = { nav("settings") }, label = { Text("Nível: HSK 1–${app.prefs.hskLevel}") })
                Text("   🔥 $streak dia(s)   ·   hoje: $today respostas", style = MaterialTheme.typography.labelMedium)
            }
            Gap(8)
            ElevatedCard(Modifier.fillMaxWidth().clickable { nav("tips/${Mode.SRS.name}") }) {
                Column(Modifier.padding(16.dp)) {
                    Text(Mode.SRS.title, style = MaterialTheme.typography.titleLarge)
                    Text("${counts.first} para revisar · ${counts.second} novas · ${counts.third} no total", style = MaterialTheme.typography.bodyMedium)
                    Gap(6)
                    Row {
                        Button(onClick = { nav("tips/${Mode.SRS.name}") }, enabled = counts.first + counts.second > 0) { Text("Revisar") }
                        TextButton(onClick = { nav("dictionary") }) { Text("Adicionar palavras") }
                    }
                }
            }
            Gap(12)
            Text("Treino de escuta", style = MaterialTheme.typography.titleMedium)
            for (m in listOf(Mode.WORD_TONES, Mode.SYLLABLE_CHOICE, Mode.SENTENCE, Mode.MINIMAL_PAIRS, Mode.NEUTRAL, Mode.TYPING)) {
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { nav("tips/${m.name}") }) {
                    Column(Modifier.padding(14.dp)) {
                        Text(m.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(m.subtitle, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (!app.native.exists) {
                Gap(8)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer), modifier = Modifier.fillMaxWidth().clickable { nav("settings") }) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Mais vozes nativas", fontWeight = FontWeight.SemiBold)
                        Text("Importe seu android.db (Local Audio Server do Anki) em Configurações para treinar com dezenas de falantes.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Gap(12)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { nav("dictionary") }) { Text("Dicionário") }
                OutlinedButton(onClick = { nav("stats") }) { Text("Estatísticas") }
                OutlinedButton(onClick = { nav("alltips") }) { Text("Dicas") }
                OutlinedButton(onClick = { nav("about") }) { Text("Sobre") }
            }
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
            Text(mode.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Gap(8)
            TipCard(tip)
            TextButton(onClick = { i++ }) { Text("Outra dica") }
            Gap(16)
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("Começar") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = !app.prefs.showTips, onCheckedChange = { app.prefs.showTips = !it })
                Text("Não mostrar dicas antes das sessões", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun TipCard(tip: Tip) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(tip.title, style = MaterialTheme.typography.titleLarge)
            Gap(8)
            Text(tip.body, style = MaterialTheme.typography.bodyLarge, lineHeight = 24.sp)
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
