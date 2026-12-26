package app.tonetrainer.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tonetrainer.audio.VoiceCycle
import app.tonetrainer.audio.playVoice
import app.tonetrainer.ui.components.VoiceControls
import app.tonetrainer.App
import app.tonetrainer.audio.AudioRef
import app.tonetrainer.data.Card
import app.tonetrainer.data.Sandhi
import app.tonetrainer.data.shortDefs
import app.tonetrainer.practice.Grading
import app.tonetrainer.practice.Mode
import app.tonetrainer.srs.Fsrs
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.FeedbackCard
import app.tonetrainer.ui.components.SessionHeader
import app.tonetrainer.ui.components.Gap
import app.tonetrainer.ui.components.HskBadge
import app.tonetrainer.ui.components.Mark
import app.tonetrainer.ui.components.ToneColumn
import app.tonetrainer.ui.components.hanziText
import app.tonetrainer.ui.components.pinyinText
import app.tonetrainer.ui.components.toneLabels
import app.tonetrainer.ui.theme.CorrectGreen
import app.tonetrainer.ui.theme.WrongRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SrsVM : ViewModel() {
    private val app = App.instance
    val s = SessionState<Card>()
    val answers = mutableStateListOf<Int?>()
    /** 0 = answering, 1 = second try after listening, 2 = revealed */
    var phase by mutableStateOf(0)
    var firstTryOk by mutableStateOf(false)
    var voices by mutableStateOf<VoiceCycle?>(null)
    var fallbackAudio by mutableStateOf<AudioRef?>(null)
    var shownAt = 0L
    var nextIntervals by mutableStateOf<Map<Int, String>>(emptyMap())
    var playing by mutableStateOf(false)

    init {
        viewModelScope.launch {
            val cards = withContext(Dispatchers.IO) { app.user.dueCards(app.prefs.newCardsPerDay) }
            s.queue.addAll(cards); s.loading = false
            if (cards.isEmpty()) s.error = "Nada para revisar agora. Adicione palavras pelo Dicionário (ou ao final dos exercícios) e volte mais tarde."
            else prepare()
        }
    }

    private fun prepare() {
        val c = s.current ?: return
        answers.clear(); repeat(c.syls.size) { answers.add(null) }
        phase = 0; firstTryOk = false
        val refs = app.audioIndex.forPinyin(c.pinyin)
        fallbackAudio = if (refs.isEmpty()) app.audioIndex.syllableSequence(c.pinyin) else null
        voices = VoiceCycle(refs.ifEmpty { listOfNotNull(fallbackAudio) }, c.simp)
        shownAt = System.currentTimeMillis()
        nextIntervals = listOf(Fsrs.AGAIN, Fsrs.HARD, Fsrs.GOOD, Fsrs.EASY).associateWith { g ->
            val ns = Fsrs.review(c.state, g)
            fmt(ns.due - System.currentTimeMillis())
        }
    }

    private fun fmt(ms: Long): String {
        val m = ms / 60_000
        return when {
            m < 60 -> "${m.coerceAtLeast(1)} min"
            m < 60 * 24 -> "${m / 60} h"
            m < 60 * 24 * 30 -> "${m / 1440} d"
            m < 60 * 24 * 365 -> "${m / 43200} m"
            else -> "%.1f a".format(m / 525600.0)
        }
    }

    fun acceptable(): List<Set<Int>> { val c = s.current!!; return Grading.word(c.simp, c.syls) }

    fun check() {
        val c = s.current ?: return
        val acc = acceptable()
        val ok = c.syls.indices.all { answers[it] != null && answers[it] in acc[it] }
        app.user.logAttempt(Mode.SRS.key, "${c.simp}|${c.pinyin}", c.syls.joinToString("") { "${it.tone}" },
            answers.joinToString("") { "${it ?: 0}" }, ok, null)
        if (phase == 0) {
            firstTryOk = ok
            phase = if (ok) 2 else 1
            if (!ok) play()
        } else phase = 2
    }

    fun dontKnow() { firstTryOk = false; phase = 1; play() }

    fun play() {
        val cycle = voices ?: return
        viewModelScope.launch { playing = true; app.player.playVoice(cycle); playing = false }
    }

    fun otherVoice() { if (voices?.next() != null) play() }

    fun pickVoice(ref: AudioRef) { voices?.choose(ref); play() }

    fun grade(g: Int) {
        val c = s.current ?: return
        val updated = app.user.saveReview(c, g)
        s.record(g != Fsrs.AGAIN, c)
        if (g == Fsrs.AGAIN && s.queue.count { it.id == c.id } < 3) {
            // relearning: see the card again later in this session
            s.queue.add(minOf(s.queue.size, s.index + 5), updated)
        }
        s.index++
        if (!s.finished) prepare()
    }

    /** Grade suggested by performance; the learner can override it. */
    fun suggested(): Int = when {
        !firstTryOk -> Fsrs.AGAIN
        System.currentTimeMillis() - shownAt < 4000 -> Fsrs.EASY
        System.currentTimeMillis() - shownAt > 15000 -> Fsrs.HARD
        else -> Fsrs.GOOD
    }
}

@Composable
fun SrsSessionScreen(onBack: () -> Unit, onDone: (Int, Int) -> Unit) {
    val vm: SrsVM = viewModel { SrsVM() }
    val s = vm.s
    val prefs = App.instance.prefs
    Scaffold(topBar = { AppBar(Mode.SRS.title, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SessionGate(s, onDone) { c ->
                SessionHeader(s.index, s.queue.size, s.correct, if (c.state.isNew) "nova" else null)
                Gap(12)
                HskBadge(androidx.compose.runtime.remember(c.simp, App.instance.prefs.hskVersion) { App.instance.content.hskOf(c.simp) })
                Text(if (vm.phase == 2) hanziText(c.simp, c.syls) else androidx.compose.ui.text.AnnotatedString(c.simp), fontSize = 56.sp)
                if (vm.phase == 2) Text(pinyinText(c.syls), fontSize = 24.sp)
                Text(shortDefs(c.defs), style = MaterialTheme.typography.bodyMedium)
                Gap(12)
                when (vm.phase) {
                    0 -> Text("Qual é o tom de cada sílaba? Tente lembrar antes de ouvir.", style = MaterialTheme.typography.bodySmall)
                    1 -> {
                        Text("Ouça e tente distinguir os tons.", color = WrongRed)
                        TextButton(onClick = { vm.play() }) {
                            Text(if (vm.fallbackAudio == null && vm.voices?.all?.isNotEmpty() == true) "▶ Ouvir" else if (vm.fallbackAudio != null) "▶ Ouvir sílabas isoladas" else "Sem áudio para esta palavra")
                        }
                        VoiceControls(vm.voices, c.simp, vm.playing, vm::otherVoice, vm::pickVoice)
                    }
                }
                val acc = vm.acceptable()
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    c.syls.forEachIndexed { i, syl ->
                        val marks = HashMap<Int, Mark>()
                        if (vm.phase == 2) {
                            vm.answers[i]?.let { a -> marks[a] = if (a in acc[i]) Mark.CORRECT else Mark.WRONG }
                            if (vm.answers[i] !in acc[i]) marks[syl.tone] = Mark.ANSWER
                        }
                        ToneColumn(
                            header = if (prefs.showBaseInSrs) syl.base.replace('v', 'ü') else "${i + 1}ª",
                            labels = toneLabels(), selected = vm.answers[i], marks = marks, enabled = vm.phase < 2,
                            onSelect = { t -> vm.answers[i] = t }, modifier = Modifier.width(96.dp),
                        )
                    }
                }
                Gap(12)
                if (vm.phase < 2) {
                    Button(onClick = { vm.check() }, enabled = vm.answers.all { it != null }, modifier = Modifier.fillMaxWidth()) { Text("Verificar") }
                    if (vm.phase == 0) OutlinedButton(onClick = { vm.dontKnow() }, modifier = Modifier.fillMaxWidth()) { Text("Não sei — ouvir") }
                } else {
                    FeedbackCard(vm.firstTryOk, if (vm.firstTryOk) "Correto!" else "Resposta em verde") {
                        Sandhi.explain(c.simp, c.syls)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Grading.neutralNote(c.simp, c.syls)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    TextButton(onClick = { vm.play() }) { Text("▶ Ouvir") }
                    VoiceControls(vm.voices, c.simp, vm.playing, vm::otherVoice, vm::pickVoice)
                    val sug = vm.suggested()
                    Text("Como foi? (sugestão destacada)", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        val opts = if (vm.firstTryOk) listOf(Fsrs.HARD to "Difícil", Fsrs.GOOD to "Bom", Fsrs.EASY to "Fácil") else listOf(Fsrs.AGAIN to "Errei")
                        for ((g, label) in opts) {
                            val content: @Composable () -> Unit = {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(label); Text(vm.nextIntervals[g] ?: "", fontSize = 11.sp) }
                            }
                            if (g == sug) Button(onClick = { vm.grade(g) }, modifier = Modifier.weight(1f)) { content() }
                            else OutlinedButton(onClick = { vm.grade(g) }, modifier = Modifier.weight(1f)) { content() }
                        }
                    }
                }
            }
        }
    }
}
