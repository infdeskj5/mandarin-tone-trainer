package app.tonetrainer.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tonetrainer.App
import app.tonetrainer.audio.AudioRef
import app.tonetrainer.data.Pinyin
import app.tonetrainer.data.Sandhi
import app.tonetrainer.data.Syl
import app.tonetrainer.practice.Grading
import app.tonetrainer.practice.Mode
import app.tonetrainer.practice.WordItem
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.FeedbackCard
import app.tonetrainer.ui.components.SessionHeader
import app.tonetrainer.ui.components.BigPlayButton
import app.tonetrainer.ui.components.Gap
import app.tonetrainer.ui.components.HskBadge
import app.tonetrainer.ui.components.Mark
import app.tonetrainer.ui.components.ToneColumn
import app.tonetrainer.ui.components.hanziText
import app.tonetrainer.ui.components.pinyinText
import app.tonetrainer.ui.components.syllableLabels
import app.tonetrainer.ui.components.toneLabels
import app.tonetrainer.ui.theme.CorrectGreen
import app.tonetrainer.ui.theme.WrongRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shared state for session-based practice: queue, re-queueing of mistakes, score. */
open class SessionState<T> {
    val queue = mutableStateListOf<T>()
    var index by mutableStateOf(0)
    var correct by mutableStateOf(0)
    var answered by mutableStateOf(0)
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    val missed = mutableStateListOf<T>()
    private val requeued = HashSet<Int>()

    val current: T? get() = queue.getOrNull(index)
    val finished get() = !loading && index >= queue.size

    fun record(ok: Boolean, item: T) {
        answered++
        if (ok) correct++ else {
            if (item !in missed) missed.add(item)
            // expanding retrieval: ask a missed item again a few items later (once)
            if (requeued.add(index)) queue.add(minOf(queue.size, index + 4), item)
        }
    }
}

/**
 * Shows loading / error / end-of-session states, then [content] for the current item.
 * Kept as a regular composable (no early returns inside inline layout lambdas, which
 * corrupt the composition's slot table).
 */
@Composable
fun <T : Any> ColumnScope.SessionGate(s: SessionState<T>, onDone: (Int, Int) -> Unit, content: @Composable ColumnScope.(T) -> Unit) {
    val current = s.current
    val error = s.error
    when {
        s.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
        error != null -> Text(error)
        s.finished -> LaunchedEffect(Unit) { onDone(s.correct, s.answered) }
        current != null -> content(current)
    }
}

class WordSessionVM(val mode: Mode) : ViewModel() {
    private val app = App.instance
    val s = SessionState<WordItem>()
    var audio by mutableStateOf<AudioRef?>(null)
    var answers = mutableStateListOf<Int?>()
    var typed = mutableStateListOf<Syl>()
    var typing by mutableStateOf("")
    var checked by mutableStateOf(false)
    var results = mutableStateListOf<Boolean>()
    var playing by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var addedToSrs by mutableStateOf(false)
    private var lastSpeaker: String? = null

    init {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { app.generator.wordItems(app.prefs.sessionLength) }
            s.queue.addAll(items)
            s.loading = false
            if (items.isEmpty()) s.error = "Nenhuma palavra com áudio para o nível HSK ${app.prefs.hskLevel}. " +
                "Verifique as vozes ativadas e o acesso à internet nas configurações."
            else prepare()
        }
    }

    private fun prepare() {
        val item = s.current ?: return
        answers.clear(); repeat(item.syls.size) { answers.add(null) }
        typed.clear(); typing = ""; checked = false; results.clear(); message = null
        addedToSrs = "${item.word.simp}|${item.word.pinyin}" in app.user.cardKeys()
        // High-variability training: prefer a different voice from the previous item
        val pool = item.audio.filter { it.speaker != lastSpeaker }.ifEmpty { item.audio }
        audio = app.generator.pick(pool)
        lastSpeaker = audio?.speaker
        // prefetch the next item
        s.queue.getOrNull(s.index + 1)?.audio?.firstOrNull()?.let { r -> viewModelScope.launch { runCatching { app.player.fetch(r) } } }
        if (app.prefs.autoPlay) play()
    }

    fun play(ref: AudioRef? = audio) {
        ref ?: return
        viewModelScope.launch {
            playing = true
            try {
                app.player.play(ref)
                message = null
            } catch (e: Exception) {
                // Try the other recordings of this word before giving up (e.g. offline: bundled syllables).
                val fallback = s.current?.audio.orEmpty().filter { it.key != ref.key }
                var ok = false
                for (alt in fallback) {
                    try { app.player.play(alt); audio = alt; lastSpeaker = alt.speaker; ok = true; break } catch (_: Exception) {}
                }
                message = if (ok) null else "Não foi possível tocar o áudio (${e.message}). Verifique a conexão ou ative outras vozes."
            }
            playing = false
        }
    }

    fun otherVoice() {
        val item = s.current ?: return
        val others = item.audio.filter { it.key != audio?.key }
        if (others.isEmpty()) return
        audio = app.generator.pick(others)
        play()
    }

    fun select(col: Int, tone: Int) { if (!checked) answers[col] = tone }

    fun submit() {
        val item = s.current ?: return
        val acceptable = Grading.word(item.word.simp, item.syls)
        val answerSyls: List<Syl?> = if (mode == Mode.TYPING) typed.toList() else answers.mapIndexed { i, t -> t?.let { Syl(item.syls[i].base, it) } }
        results.clear()
        for (i in item.syls.indices) {
            val a = answerSyls.getOrNull(i)
            results.add(a != null && a.base == item.syls[i].base && a.tone in acceptable[i])
        }
        val ok = results.all { it } && answerSyls.size == item.syls.size
        checked = true
        s.record(ok, item)
        app.user.logAttempt(
            mode.key, item.word.key, item.pattern,
            answerSyls.joinToString("") { "${it?.tone ?: 0}" }, ok, audio?.speaker,
        )
    }

    fun next() { s.index++; if (!s.finished) prepare() }

    fun addToSrs() { s.current?.let { app.user.addCard(it.word); addedToSrs = true } }

    /** Plays what the learner answered, syllable by syllable, for contrast. */
    fun playMyAnswer() {
        val item = s.current ?: return
        val syls = if (mode == Mode.TYPING) typed.toList() else answers.mapIndexed { i, t -> Syl(item.syls[i].base, t ?: 5) }
        val ref = app.audioIndex.syllableSequence(Pinyin.toNumbered(syls)) ?: run { message = "Sem gravação para essas sílabas."; return }
        play(ref)
    }

    // ------------------------------------------------------------ typing
    fun suggestions(): List<Syl> {
        val p = typing.trim().lowercase().replace("ü", "v").replace("u:", "v")
        if (p.isEmpty()) return emptyList()
        val bases = app.content.bases.filter { it.startsWith(p) }.sortedWith(compareBy({ it != p }, { it.length }, { it }))
        return bases.take(4).flatMap { b -> (1..5).map { Syl(b, it) } }
    }

    fun onTypingChange(v: String) {
        val t = v.lowercase()
        // "sheng1" -> commit directly
        val m = Regex("^([a-züv:]+)([1-5])$").find(t.trim())
        if (m != null) {
            val parsed = Pinyin.parseTyped(t.trim())
            if (parsed != null && parsed.base in app.content.bases) { typed.add(parsed); typing = ""; return }
        }
        if (t.endsWith(" ")) {
            val parsed = Pinyin.parseTyped(t.trim())
            if (parsed != null && parsed.base in app.content.bases && t.trim().any { it !in 'a'..'z' }) { typed.add(parsed); typing = ""; return }
        }
        typing = t.trimStart()
    }

    fun commit(s: Syl) { typed.add(s); typing = "" }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordSessionScreen(mode: Mode, onBack: () -> Unit, onDone: (Int, Int) -> Unit) {
    val vm: WordSessionVM = viewModel(key = mode.name) { WordSessionVM(mode) }
    val s = vm.s
    Scaffold(topBar = { AppBar(mode.title, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SessionGate(s, onDone) { item ->
                SessionHeader(s.index, s.queue.size, s.correct)
                Gap(16)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BigPlayButton(onClick = { vm.play() }, enabled = !vm.playing)
                }
                if (item.audio.size > 1) TextButton(onClick = { vm.otherVoice() }) { Text("Outra voz (${item.audio.map { it.speaker }.distinct().size} vozes)") }
                Text("${item.syls.size} sílaba" + if (item.syls.size > 1) "s" else "", style = MaterialTheme.typography.labelLarge)
                Gap(12)

                when (mode) {
                    Mode.TYPING -> TypingInput(vm, item)
                    else -> Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item.syls.forEachIndexed { i, syl ->
                            val marks = HashMap<Int, Mark>()
                            if (vm.checked) {
                                val acc = Grading.word(item.word.simp, item.syls)[i]
                                vm.answers[i]?.let { a -> marks[a] = if (a in acc) Mark.CORRECT else Mark.WRONG }
                                if (vm.answers[i] !in acc) marks[syl.tone] = Mark.ANSWER
                            }
                            ToneColumn(
                                header = if (mode == Mode.WORD_TONES) "${i + 1}ª" else null,
                                labels = if (mode == Mode.SYLLABLE_CHOICE) syllableLabels(syl.base) else toneLabels(),
                                selected = vm.answers[i], marks = marks, enabled = !vm.checked,
                                onSelect = { vm.select(i, it) }, modifier = Modifier.width(if (mode == Mode.SYLLABLE_CHOICE) 112.dp else 96.dp),
                            )
                        }
                    }
                }
                Gap(16)
                vm.message?.let { Text(it, color = WrongRed) }
                if (!vm.checked) {
                    val ready = if (mode == Mode.TYPING) vm.typed.isNotEmpty() else vm.answers.all { it != null }
                    Button(onClick = { vm.submit() }, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text("Verificar") }
                } else {
                    WordFeedback(vm, item)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypingInput(vm: WordSessionVM, item: WordItem) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        vm.typed.forEachIndexed { i, syl ->
            val mark = if (vm.checked) vm.results.getOrNull(i) else null
            InputChip(
                selected = false,
                onClick = { if (!vm.checked) vm.typed.removeAt(i) },
                label = { Text(syl.marked, fontSize = 18.sp, color = when (mark) { true -> CorrectGreen; false -> WrongRed; null -> MaterialTheme.colorScheme.onSurface }) },
                trailingIcon = if (!vm.checked) ({ Text("✕") }) else null,
            )
        }
    }
    if (!vm.checked) {
        OutlinedTextField(
            value = vm.typing, onValueChange = vm::onTypingChange,
            label = { Text("Digite a sílaba (ex.: sheng ou sheng1)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, capitalization = KeyboardCapitalization.None, autoCorrect = false),
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            for (sug in vm.suggestions()) SuggestionChip(onClick = { vm.commit(sug) }, label = { Text(sug.marked + if (sug.tone == 5) "·" else "", fontSize = 16.sp) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordFeedback(vm: WordSessionVM, item: WordItem) {
    val app = App.instance
    val ok = vm.results.all { it } && (vm.mode != Mode.TYPING || vm.typed.size == item.syls.size)
    FeedbackCard(ok) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Gap(8)
            Text(hanziText(item.word.simp, item.syls), fontSize = 48.sp)
            Text(pinyinText(item.syls), fontSize = 24.sp)
            Sandhi.explain(item.word.simp, item.syls)?.let { ex ->
                Text("Pronúncia: " + Sandhi.surface(item.word.simp, item.syls).joinToString(" ") { it.marked } + "  ($ex)", style = MaterialTheme.typography.bodySmall)
            }
            Grading.neutralNote(item.word.simp, item.syls)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Gap(4)
            HskBadge(item.word.hsk)
            Gap(4)
            Text(item.word.shortDefs, style = MaterialTheme.typography.bodyMedium)
            Gap(6)
            vm.audio?.let { a ->
                val rec = (a as? AudioRef.Clip)?.recordedWord ?: (a as? AudioRef.Remote)?.recordedWord
                Text(
                    "Voz: ${a.speaker}" + if (rec != null && rec != item.word.simp) " · gravação de $rec (mesma pronúncia)" else "",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Gap(8)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { vm.play() }, label = { Text("Ouvir de novo") })
                if (!ok && vm.mode != Mode.TYPING) AssistChip(onClick = { vm.playMyAnswer() }, label = { Text("Ouvir minha resposta") })
                AssistChip(onClick = { vm.addToSrs() }, enabled = !vm.addedToSrs, label = { Text(if (vm.addedToSrs) "Na revisão ✓" else "+ Revisão") })
            }
            val homs = androidx.compose.runtime.remember(item.word.key) { app.content.homophones(item.word.pinyin, 6).filter { it.simp != item.word.simp } }
            if (homs.isNotEmpty()) Text("Homófonos: " + homs.joinToString("  ") { it.simp }, style = MaterialTheme.typography.bodySmall)
        }
    }
    Gap(12)
    Button(onClick = { vm.next() }, modifier = Modifier.fillMaxWidth()) { Text("Próxima") }
}

@Composable
fun SessionSummary(correct: Int, total: Int, onAgain: () -> Unit, onHome: () -> Unit) {
    val pct = if (total > 0) correct * 100 / total else 0
    val anim = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(pct) { anim.animateTo(pct / 100f, androidx.compose.animation.core.tween(900)) }
    val ringColor = when {
        pct >= 90 -> CorrectGreen
        pct >= 70 -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.tertiary
    }
    Scaffold(topBar = { AppBar("Resultado") }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(
                    progress = { anim.value }, modifier = Modifier.size(200.dp), strokeWidth = 16.dp, color = ringColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest, strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$pct%", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                    Text("$correct de $total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Gap(28)
            Text(
                when {
                    pct >= 90 -> "Excelente! 太棒了！"
                    pct >= 70 -> "Bom trabalho! 很好！"
                    else -> "Continue praticando! 加油！"
                },
                style = MaterialTheme.typography.headlineSmall,
            )
            Gap(8)
            Text(
                when {
                    pct >= 90 -> "Considere subir o nível HSK ou praticar com 3 ou mais sílabas."
                    pct >= 70 -> "Os itens que você errou vão aparecer com mais frequência."
                    else -> "Errar e corrigir é como o ouvido aprende. Sessões curtas todos os dias rendem mais."
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Gap(32)
            Button(onClick = onAgain, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Nova sessão") }
            Gap(8)
            OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Início") }
        }
    }
}
