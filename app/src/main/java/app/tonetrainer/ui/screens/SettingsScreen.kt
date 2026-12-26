package app.tonetrainer.ui.screens

import android.app.Activity
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tonetrainer.App
import app.tonetrainer.data.NativeAudioDb
import app.tonetrainer.data.Speaker
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.Gap
import app.tonetrainer.ui.components.HGap
import app.tonetrainer.ui.components.Labeled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Import state lives outside the screen so the work survives navigation. */
object ImportState {
    var running by mutableStateOf(false)
    var progress by mutableStateOf<NativeAudioDb.Progress?>(null)
    var result by mutableStateOf<String?>(null)

    fun start(uri: Uri) {
        val app = App.instance
        if (running) return
        running = true; result = null
        app.appScope.launch(Dispatchers.IO) {
            result = try {
                val r = app.native.import(uri, app.content) { progress = it }
                app.prefs.audioChanged()
                app.player.clearCache()
                buildString {
                    append("${r.accepted} gravações aprovadas de ${r.entries} (${r.speakers} falantes")
                    if (r.flaggedSpeakers > 0) append("; ${r.flaggedSpeakers} com perfil Taiwan/HK desativados")
                    append(").\nDescartadas: ")
                    append(r.rejected.entries.sortedByDescending { it.value }.joinToString("; ") { "${it.key}: ${it.value}" })
                    append("\nO arquivo copiado foi apagado do armazenamento interno.")
                }
            } catch (e: Throwable) {
                "Falha na importação: ${e.message}"
            } finally {
                running = false
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val app = App.instance
    val prefs = app.prefs
    @Suppress("UNUSED_VARIABLE") val v = prefs.version // recompose on change
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { ImportState.start(it) } }
    var speakers by remember { mutableStateOf<List<Speaker>>(emptyList()) }
    var counts by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var cache by remember { mutableStateOf(0L) }
    LaunchedEffect(prefs.audioVersion, ImportState.running) {
        withContext(Dispatchers.IO) {
            speakers = app.content.speakers() + app.native.speakers()
            counts = app.content.sentenceCounts()
            cache = app.player.cacheSize()
        }
    }
    // keep the screen on while importing a large file
    LaunchedEffect(ImportState.running) {
        val w = (ctx as? Activity)?.window ?: return@LaunchedEffect
        if (ImportState.running) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    Scaffold(topBar = { AppBar("Configurações", onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Labeled("Versão do HSK") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = prefs.hskVersion == 2, onClick = { prefs.hskVersion = 2 }, label = { Text("HSK 2.0 (6 níveis)") })
                    FilterChip(selected = prefs.hskVersion == 3, onClick = { prefs.hskVersion = 3 }, label = { Text("HSK 3.0 (1–6 e 7–9)") })
                }
                Text(
                    if (prefs.hskVersion == 3) "HSK 3.0 (2021): cerca de 11 mil palavras em 6 níveis mais a faixa 7–9. As gravações de Yue Tan cobrem a lista do HSK 2.0 e as do Lingua Libre, parte dela; " +
                        "palavras novas do 3.0 só têm áudio se estiverem na sua base importada ou forem homófonas de uma palavra gravada."
                    else "HSK 2.0: 5 mil palavras em 6 níveis, a lista usada na maioria dos livros e baralhos.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Labeled("Nível (palavras e frases até este nível)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (lv in 1..prefs.maxHskLevel) FilterChip(selected = prefs.hskLevel == lv, onClick = { prefs.hskLevel = lv }, label = { Text(prefs.hskName(lv) ?: "HSK $lv") })
                }
                val n = counts.filterKeys { it <= prefs.hskLevel }.values.sum()
                Text("$n frases com áudio nativo disponíveis até o ${prefs.hskName(prefs.hskLevel)} (antes de filtrar as vozes).", style = MaterialTheme.typography.bodySmall)
            }
            Labeled("Itens por sessão") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (x in listOf(10, 15, 20, 30)) FilterChip(selected = prefs.sessionLength == x, onClick = { prefs.sessionLength = x }, label = { Text("$x") })
                }
            }
            Labeled("Sílabas por palavra (exercícios de palavras)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Adaptativo", 1 to "1", 2 to "2", 3 to "3+").forEach { (k, l) ->
                        FilterChip(selected = prefs.syllableMode == k, onClick = { prefs.syllableMode = k }, label = { Text(l) })
                    }
                }
                Text("Adaptativo: começa com monossílabos e avança quando você acerta ≥ 75%.", style = MaterialTheme.typography.bodySmall)
            }
            Labeled("Novas palavras por dia (revisão espaçada)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (x in listOf(5, 10, 20, 30, 50)) FilterChip(selected = prefs.newCardsPerDay == x, onClick = { prefs.newCardsPerDay = x }, label = { Text("$x") })
                }
            }
            Labeled("Tema") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Sistema", "Claro", "Escuro").forEachIndexed { i, label ->
                        FilterChip(selected = prefs.themeMode == i, onClick = { prefs.themeMode = i }, label = { Text(label) })
                    }
                }
            }
            Labeled("Velocidade das frases") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (x in listOf(0.7f, 0.85f, 1f)) FilterChip(selected = prefs.sentenceSpeed == x, onClick = { prefs.sentenceSpeed = x }, label = { Text("${(x * 100).toInt()}%") })
                }
            }
            Toggle("Dicas antes das sessões", prefs.showTips) { prefs.showTips = it }
            Toggle("Tocar o áudio automaticamente", prefs.autoPlay) { prefs.autoPlay = it }
            Toggle("Cores dos tons (1 vermelho, 2 verde, 3 azul, 4 roxo)", prefs.toneColors) { prefs.toneColors = it }
            Toggle(
                "Aceitar só o tom neutro",
                prefs.strictNeutral,
                "Desligado: onde o neutro é opcional, o tom cheio também vale (书记 shūji ou shūjì), como na fala " +
                    "cuidadosa e em Taiwan. Ligado: só o neutro conta como certo.",
            ) { prefs.strictNeutral = it }
            Toggle("Mostrar a sílaba (sem tom) na revisão espaçada", prefs.showBaseInSrs) { prefs.showBaseInSrs = it }
            Toggle("Áudio online (palavras de Yue Tan e do Lingua Libre, frases do Tatoeba; ficam em cache)", prefs.allowOnline) { prefs.allowOnline = it }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("Vozes", style = MaterialTheme.typography.titleMedium)
            Text(
                "Treinar com várias vozes melhora a percepção dos tons (HVPT). Vozes com provável sotaque de Taiwan/Hong Kong " +
                    "(maioria das gravações em caracteres tradicionais) vêm desativadas.",
                style = MaterialTheme.typography.bodySmall,
            )
            // Imported speakers can number in the thousands: show a summary, never one row per speaker.
            val imported = speakers.filter { it.kind == "imported" }
            if (imported.isNotEmpty()) {
                Text("Importadas (android.db)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                val flagged = imported.count { it.flagged }
                val on = imported.count { prefs.speakerEnabled(it) }
                Text(
                    "${imported.size} vozes, ${imported.sumOf { it.items }} gravações. $on ativas" +
                        (if (flagged > 0) "; $flagged com maioria de formas tradicionais (provável Taiwan/HK) ficam desativadas no padrão." else "."),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(Modifier.padding(top = 4.dp)) {
                    OutlinedButton(onClick = { prefs.setSpeakersEnabled(imported) { !it.flagged } }) { Text("Padrão") }
                    OutlinedButton(onClick = { prefs.setSpeakersEnabled(imported) { true } }, Modifier.padding(start = 8.dp)) { Text("Ativar todas") }
                }
            }
            val groups = listOf("syllable" to "Sílabas", "word" to "Palavras", "sentence" to "Frases (Tatoeba)")
            for ((kind, title) in groups) {
                val list = speakers.filter { it.kind == kind }
                if (list.isEmpty()) continue
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                for (s in list) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name + if (s.flagged) "  ⚠" else "", fontWeight = FontWeight.SemiBold)
                            Text("${s.note} · ${s.license}", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = prefs.speakerEnabled(s), onCheckedChange = { prefs.setSpeakerEnabled(s, it) })
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("Importar áudios nativos (android.db)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Use o android.db gerado pelo add-on Local Audio Server do Anki (pastas por autor, arquivos com o nome da palavra). " +
                    "O app copia o arquivo, guarda só pronúncias comprovadas — palavras em chinês simplificado com uma única leitura no CC-CEDICT, " +
                    "sem pronúncia de Taiwan divergente — e reaproveita cada áudio para os homófonos exatos. Depois apaga a cópia.",
                style = MaterialTheme.typography.bodySmall,
            )
            Gap(6)
            if (ImportState.running) {
                val p = ImportState.progress
                Text(p?.stage ?: "Iniciando…")
                LinearProgressIndicator(progress = { p?.fraction ?: 0f }, modifier = Modifier.fillMaxWidth())
                Text("Pode levar alguns minutos. Mantenha o app aberto.", style = MaterialTheme.typography.bodySmall)
            } else {
                Row {
                    Button(onClick = { picker.launch(arrayOf("*/*")) }) { Text(if (app.native.exists) "Reimportar" else "Escolher android.db") }
                    if (app.native.exists) OutlinedButton(onClick = { app.native.delete(); prefs.audioChanged() }, Modifier.padding(start = 8.dp)) { Text("Remover base") }
                }
            }
            ImportState.result?.let { Card(Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(it, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall) } }
            if (app.native.exists) Text("Base de pronúncias: ${app.native.file.length() / 1_000_000} MB", style = MaterialTheme.typography.bodySmall)

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("Cache de áudio: ${cache / 1_000_000} MB", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { app.player.clearCache(); cache = 0 }) { Text("Limpar cache") }
            Gap(24)
        }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, help: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label)
            if (help != null) Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HGap(8)
        Switch(checked = value, onCheckedChange = onChange)
    }
}
