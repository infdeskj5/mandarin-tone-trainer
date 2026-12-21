package app.tonetrainer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tonetrainer.App
import app.tonetrainer.audio.AudioRef
import app.tonetrainer.data.Pinyin
import app.tonetrainer.data.Sandhi
import app.tonetrainer.data.Sentence
import app.tonetrainer.data.Word
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.BigPlayButton
import app.tonetrainer.ui.components.Gap
import app.tonetrainer.ui.components.HskBadge
import app.tonetrainer.ui.components.Mark
import app.tonetrainer.ui.components.ToneSlot
import app.tonetrainer.ui.components.hanziText
import app.tonetrainer.ui.components.pinyinText
import app.tonetrainer.ui.components.toneColor
import app.tonetrainer.ui.theme.CorrectGreen
import app.tonetrainer.ui.theme.WrongRed
import app.tonetrainer.practice.Grading
import app.tonetrainer.practice.Mode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SentenceVM : ViewModel() {
    private val app = App.instance
    val s = SessionState<Sentence>()
    var units by mutableStateOf<List<Sandhi.Unit>>(emptyList())
    var acceptable by mutableStateOf<List<Set<Int>>>(emptyList())
    val answers = mutableStateListOf<Int?>()
    var cursor by mutableStateOf(0)
    var step by mutableStateOf(0) // 0 tones, 1 meaning, 2 reveal
    var hintPinyin by mutableStateOf(false)
    var hintChars by mutableStateOf(false)
    var hintTranslation by mutableStateOf(false)
    var slow by mutableStateOf(false)
    var meaningOptions by mutableStateOf<List<String>>(emptyList())
    var meaningChoice by mutableStateOf<String?>(null)
    var toneScore by mutableStateOf(0)
    var playing by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)

    init {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { app.generator.sentences(app.prefs.sessionLength.coerceAtMost(12)) }
            s.queue.addAll(items)
            s.loading = false
            if (items.isEmpty()) s.error = if (!app.prefs.allowOnline) "As frases são reproduzidas a partir do tatoeba.org: ative o áudio online nas configurações."
            else "Nenhuma frase para o nível HSK ${app.prefs.hskLevel} com as vozes ativadas."
            else prepare()
        }
    }

    private fun prepare() {
        val sen = s.current ?: return
        val list = ArrayList<Sandhi.Unit>()
        val extra = ArrayList<Set<Int>>()
        sen.tokens.forEach { t ->
            if (t.word != null && t.pinyin != null) {
                val syls = Pinyin.parse(t.pinyin)
                val chars = Pinyin.charsPerSyl(t.word, syls)
                syls.forEachIndexed { i, sy -> list.add(Sandhi.Unit(sy, chars[i])) }
                extra += Grading.withOptionalNeutral(t.word, syls, syls.map { emptySet() })
            } else if (list.isNotEmpty() && t.punct != null && t.punct.isNotBlank()) {
                list[list.lastIndex] = list.last().copy(boundaryAfter = true)
            }
        }
        units = list
        acceptable = Sandhi.acceptable(list).mapIndexed { i, s -> s + extra.getOrElse(i) { emptySet() } }
        answers.clear(); repeat(list.size) { answers.add(null) }
        cursor = 0; step = 0; hintPinyin = false; hintChars = false; hintTranslation = false
        meaningChoice = null; message = null
        meaningOptions = (app.generator.translationDistractors(sen) + sen.translation).shuffled()
        s.queue.getOrNull(s.index + 1)?.let { n -> viewModelScope.launch { runCatching { app.player.fetch(AudioRef.Remote(n.audioUrl, n.speaker)) } } }
        if (app.prefs.autoPlay) play()
    }

    fun play() {
        val sen = s.current ?: return
        viewModelScope.launch {
            playing = true
            try { app.player.play(AudioRef.Remote(sen.audioUrl, sen.speaker), if (slow) 0.7f else app.prefs.sentenceSpeed) }
            catch (e: Exception) { message = "Não foi possível baixar o áudio (${e.message})." }
            playing = false
        }
    }

    fun setTone(t: Int) {
        if (step != 0 || answers.isEmpty()) return
        answers[cursor] = t
        if (cursor < answers.size - 1) cursor++
    }

    fun backspace() {
        if (step != 0) return
        if (answers[cursor] == null && cursor > 0) cursor--
        answers[cursor] = null
    }

    fun checkTones() {
        val sen = s.current ?: return
        toneScore = units.indices.count { answers[it] != null && answers[it] in acceptable[it] }
        val hints = listOf(hintPinyin, hintChars, hintTranslation).count { it }
        val ok = toneScore >= units.size * 0.8 && hints < 2
        s.record(ok, sen)
        app.user.logAttempt(Mode.SENTENCE.key, "s${sen.id}", "s${sen.id}", "$toneScore/${units.size}/h$hints", ok, sen.speaker)
        step = if (hintTranslation || sen.translation.isBlank()) 2 else 1
    }

    fun chooseMeaning(m: String) { meaningChoice = m; step = 2 }

    fun next() { s.index++; if (!s.finished) prepare() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SentenceSessionScreen(onBack: () -> Unit, onDone: (Int, Int) -> Unit) {
    val vm: SentenceVM = viewModel { SentenceVM() }
    val s = vm.s
    var wordDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    Scaffold(topBar = { AppBar(Mode.SENTENCE.title, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SessionGate(s, onDone) { sen ->
                LinearProgressIndicator(progress = { s.index.toFloat() / s.queue.size }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${s.index + 1} / ${s.queue.size}  ", style = MaterialTheme.typography.labelMedium)
                    HskBadge(sen.hsk)
                }
                Gap(12)
                BigPlayButton(onClick = { vm.play() }, enabled = !vm.playing)
                vm.message?.let { Text(it, color = WrongRed) }
                Gap(8)
                Text("${vm.units.size} sílabas", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    vm.units.forEachIndexed { i, u ->
                        val mark = if (vm.step == 0) Mark.NONE else if (vm.answers[i] in vm.acceptable[i]) Mark.CORRECT else Mark.WRONG
                        ToneSlot(
                            tone = if (vm.step == 0) vm.answers[i] else u.syl.tone,
                            selected = vm.step == 0 && vm.cursor == i, mark = mark,
                            hintBase = if (vm.hintPinyin || vm.step > 0) u.syl.base else null,
                            hintChar = if (vm.hintChars || vm.step > 0) u.char else null,
                            onClick = { if (vm.step == 0) vm.cursor = i },
                        )
                        if (u.boundaryAfter) androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
                    }
                }
                Gap(8)
                when (vm.step) {
                    0 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (t in 1..5) OutlinedButton(onClick = { vm.setTone(t) }, modifier = Modifier.weight(1f).height(52.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                                Text(if (t == 5) "·" else "${Pinyin.toneSymbol(t)}$t", color = toneColor(t), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = { vm.backspace() }, modifier = Modifier.weight(1f).height(52.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("⌫", fontSize = 20.sp) }
                        }
                        Gap(8)
                        Text("Dicas", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = vm.slow, onClick = { vm.slow = !vm.slow; vm.play() }, label = { Text("Lento") })
                            FilterChip(selected = vm.hintPinyin, onClick = { vm.hintPinyin = true }, label = { Text("Pinyin sem tons") })
                            FilterChip(selected = vm.hintChars, onClick = { vm.hintChars = true }, label = { Text("Caracteres") })
                            FilterChip(selected = vm.hintTranslation, onClick = { vm.hintTranslation = true }, label = { Text("Tradução") })
                        }
                        if (vm.hintTranslation) Text(sen.translation, style = MaterialTheme.typography.bodyMedium)
                        Gap(8)
                        Button(onClick = { vm.checkTones() }, enabled = vm.answers.all { it != null }, modifier = Modifier.fillMaxWidth()) { Text("Verificar tons") }
                    }
                    1 -> {
                        Text("Tons: ${vm.toneScore} de ${vm.units.size}", fontWeight = FontWeight.Bold)
                        Gap(8)
                        Text("O que a frase significa?", style = MaterialTheme.typography.titleMedium)
                        for (o in vm.meaningOptions) OutlinedButton(onClick = { vm.chooseMeaning(o) }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(o) }
                    }
                    else -> {
                        Text("Tons: ${vm.toneScore} de ${vm.units.size}", fontWeight = FontWeight.Bold, color = if (vm.toneScore == vm.units.size) CorrectGreen else MaterialTheme.colorScheme.onSurface)
                        vm.meaningChoice?.let { Text(if (it == sen.translation) "Sentido: correto ✓" else "Sentido: incorreto", color = if (it == sen.translation) CorrectGreen else WrongRed) }
                        Gap(8)
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text("Toque numa palavra para ver o significado", style = MaterialTheme.typography.labelSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    sen.tokens.forEach { t ->
                                        if (t.word != null && t.pinyin != null) {
                                            val syls = Pinyin.parse(t.pinyin)
                                            TextButton(onClick = { wordDialog = t.word to t.pinyin }, contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(pinyinText(syls, ""), fontSize = 14.sp)
                                                    Text(hanziText(t.word, syls), fontSize = 24.sp)
                                                }
                                            }
                                        } else Text(t.punct ?: "", fontSize = 24.sp, modifier = Modifier.padding(top = 18.dp))
                                    }
                                }
                                Gap(6)
                                sen.trPt?.let { Text("🇧🇷 $it") }
                                sen.trEn?.let { Text("🇬🇧 $it", style = MaterialTheme.typography.bodySmall) }
                                Gap(6)
                                Text("Voz: ${sen.speaker} (Tatoeba #${sen.id}) · ${sen.license}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Gap(8)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(onClick = { vm.slow = false; vm.play() }, label = { Text("Ouvir") })
                            AssistChip(onClick = { vm.slow = true; vm.play() }, label = { Text("Ouvir lento") })
                        }
                        Gap(8)
                        Button(onClick = { vm.next() }, modifier = Modifier.fillMaxWidth()) { Text("Próxima frase") }
                    }
                }
            }
        }
    }
    wordDialog?.let { (w, p) -> WordDialog(w, p) { wordDialog = null } }
}

/** Dictionary entry popup with "add to review". */
@Composable
fun WordDialog(simp: String, pinyin: String, onClose: () -> Unit) {
    val app = App.instance
    val entries: List<Word> = remember(simp) { app.content.wordsBySimp(simp).sortedBy { it.pinyin != pinyin } }
    val keys = remember { mutableStateOf(app.user.cardKeys()) }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Fechar") } },
        title = { Text(simp, fontSize = 32.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (entries.isEmpty()) Text(Pinyin.marked(pinyin) + " — sem verbete (nome próprio ou composto)")
                for (w in entries.take(5)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(pinyinText(w.syls), fontSize = 18.sp); Text("  "); HskBadge(w.hsk)
                    }
                    Text(w.shortDefs, style = MaterialTheme.typography.bodyMedium)
                    val inSrs = w.key in keys.value
                    TextButton(onClick = { app.user.addCard(w); keys.value = app.user.cardKeys() }, enabled = !inSrs) {
                        Text(if (inSrs) "Na revisão ✓" else "+ Adicionar à revisão")
                    }
                    Gap(4)
                }
            }
        },
    )
}
