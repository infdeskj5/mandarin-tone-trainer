package app.tonetrainer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tonetrainer.App
import app.tonetrainer.data.Attempt
import app.tonetrainer.practice.Mode
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.Gap
import app.tonetrainer.ui.components.toneColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StatsScreen(onBack: () -> Unit) {
    val app = App.instance
    var summary by remember { mutableStateOf<Map<String, IntArray>>(emptyMap()) }
    var attempts by remember { mutableStateOf<List<Attempt>>(emptyList()) }
    var cards by remember { mutableStateOf(Triple(0, 0, 0)) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            summary = app.user.modeSummary()
            attempts = app.user.attempts(listOf(Mode.WORD_TONES.key, Mode.SYLLABLE_CHOICE.key, Mode.TYPING.key, Mode.SRS.key), 5000)
            cards = app.user.counts()
        }
    }
    Scaffold(topBar = { AppBar("Estatísticas", onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Acertos por exercício", style = MaterialTheme.typography.titleMedium)
            for (m in Mode.entries) {
                val s = summary[m.key] ?: continue
                Text("${m.title}: ${pct(s[1], s[0])} de ${s[0]}  ·  hoje ${pct(s[3], s[2])} de ${s[2]}")
            }
            if (summary.isEmpty()) Text("Ainda sem dados. Faça uma sessão!")
            Text("Revisão: ${cards.third} palavras, ${cards.first} vencidas, ${cards.second} novas")

            Gap(16)
            Text("Matriz de confusão dos tons", style = MaterialTheme.typography.titleMedium)
            Text("Linha = tom correto, coluna = tom que você escolheu (por sílaba, sem contar sandhi).", style = MaterialTheme.typography.bodySmall)
            val m = Array(6) { IntArray(6) }
            for (a in attempts) {
                if (a.expected.length != a.answer.length) continue
                for (i in a.expected.indices) {
                    val e = a.expected[i] - '0'; val g = a.answer[i] - '0'
                    if (e in 1..5 && g in 1..5) m[e][g]++
                }
            }
            Row { Cell("", header = true); for (g in 1..5) Cell(if (g == 5) "·" else "$g", header = true, tone = g) }
            for (e in 1..5) {
                val total = m[e].sum()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cell(if (e == 5) "·" else "$e", header = true, tone = e)
                    for (g in 1..5) {
                        val f = if (total > 0) m[e][g].toFloat() / total else 0f
                        Cell(if (total > 0) "${(f * 100).toInt()}" else "–", frac = f, diag = e == g)
                    }
                    Text("  n=$total", style = MaterialTheme.typography.labelSmall)
                }
            }

            Gap(16)
            Text("Combinações mais difíceis", style = MaterialTheme.typography.titleMedium)
            val byPattern = attempts.filter { it.mode != Mode.SRS.key }.groupBy { it.expected }
                .mapValues { (_, v) -> v.size to v.count { !it.correct } }
                .filter { it.value.first >= 3 }
                .entries.sortedByDescending { it.value.second.toDouble() / it.value.first }.take(10)
            if (byPattern.isEmpty()) Text("Responda mais alguns itens para ver.")
            for ((p, v) in byPattern) {
                Text("${p.toCharArray().joinToString("-") { if (it == '5') "0" else "$it" }}: ${pct(v.first - v.second, v.first)} de acerto (${v.first} tentativas)")
            }
            Text("Os exercícios sorteiam essas combinações com mais frequência.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun pct(a: Int, b: Int) = if (b == 0) "–" else "${a * 100 / b}%"

@Composable
private fun Cell(text: String, header: Boolean = false, tone: Int = 0, frac: Float = 0f, diag: Boolean = false) {
    val bg = when {
        header -> MaterialTheme.colorScheme.surface
        diag -> androidx.compose.ui.graphics.Color(0xFF2E7D32).copy(alpha = 0.15f + 0.6f * frac)
        else -> androidx.compose.ui.graphics.Color(0xFFC62828).copy(alpha = (frac * 1.5f).coerceAtMost(0.8f))
    }
    Box(Modifier.size(46.dp).padding(1.dp).background(bg), contentAlignment = Alignment.Center) {
        Text(text, fontWeight = if (header) FontWeight.Bold else FontWeight.Normal, color = if (header && tone > 0) toneColor(tone) else MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
    }
}
