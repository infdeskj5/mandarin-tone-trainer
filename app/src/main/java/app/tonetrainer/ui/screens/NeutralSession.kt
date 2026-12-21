package app.tonetrainer.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tonetrainer.App
import app.tonetrainer.audio.AudioRef
import app.tonetrainer.data.Pinyin
import app.tonetrainer.data.Syl
import app.tonetrainer.practice.Mode
import app.tonetrainer.practice.NeutralItem
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.BigPlayButton
import app.tonetrainer.ui.components.Gap
import app.tonetrainer.ui.components.HskBadge
import app.tonetrainer.ui.components.hanziText
import app.tonetrainer.ui.components.pinyinText
import app.tonetrainer.ui.theme.CorrectGreen
import app.tonetrainer.ui.theme.WrongRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a neutral syllable sits after each tone (Chao numbers in brackets), in Portuguese. */
fun neutralPitchNote(prevTone: Int): String = when (prevTone) {
    1 -> "Depois do 1º tom o neutro soa meio-baixo [2]: o tom alto 'despenca' numa sílaba curta."
    2 -> "Depois do 2º tom o neutro soa médio [3]: a subida termina e a sílaba seguinte fica curta e solta."
    3 -> "Depois do 3º tom o neutro soa mais alto [4]: o 3º fica baixo e o neutro sobe um pouco."
    4 -> "Depois do 4º tom o neutro soa bem baixo [1]: continua a queda do 4º, curto e fraco."
    else -> "O neutro é curto e fraco e segue a altura da sílaba anterior."
}

class NeutralVM : ViewModel() {
    private val app = App.instance
    val s = SessionState<NeutralItem>()
    var chosen by mutableStateOf<Int?>(null)
    var audio by mutableStateOf<AudioRef?>(null)
    var playing by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var addedToSrs by mutableStateOf(false)
    private var lastSpeaker: String? = null

    init {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { app.generator.neutralItems(app.prefs.sessionLength) }
            s.queue.addAll(items)
            s.loading = false
            if (items.isEmpty()) s.error = "Nenhuma palavra com áudio para o nível HSK ${app.prefs.hskLevel}. " +
                "Suba o nível HSK ou verifique as vozes e o acesso à internet nas configurações."
            else prepare()
        }
    }

    private fun prepare() {
        val it = s.current ?: return
        chosen = null; message = null
        addedToSrs = "${it.item.word.simp}|${it.item.word.pinyin}" in app.user.cardKeys()
        val pool = it.item.audio.filter { a -> a.speaker != lastSpeaker }.ifEmpty { it.item.audio }
        audio = app.generator.pick(pool)
        lastSpeaker = audio?.speaker
        s.queue.getOrNull(s.index + 1)?.item?.audio?.firstOrNull()?.let { r -> viewModelScope.launch { runCatching { app.player.fetch(r) } } }
        if (app.prefs.autoPlay) play()
    }

    fun play(ref: AudioRef? = audio) {
        ref ?: return
        viewModelScope.launch {
            playing = true
            try { app.player.play(ref); message = null } catch (e: Exception) {
                val alt = s.current?.item?.audio.orEmpty().firstOrNull { it.key != ref.key }
                if (alt != null && runCatching { app.player.play(alt) }.isSuccess) { audio = alt; message = null }
                else message = "Não foi possível tocar o áudio (${e.message}). Verifique a conexão."
            }
            playing = false
        }
    }

    fun otherVoice() {
        val item = s.current ?: return
        val others = item.item.audio.filter { it.key != audio?.key }
        if (others.isEmpty()) return
        audio = app.generator.pick(others)
        play()
    }

    fun choose(i: Int) {
        val item = s.current ?: return
        if (chosen != null) return
        chosen = i
        val ok = i == item.answer
        s.record(ok, item)
        val pattern = { syls: List<Syl> -> syls.joinToString("") { "${it.tone}" } }
        app.user.logAttempt(Mode.NEUTRAL.key, item.item.word.key, item.item.pattern, pattern(item.options[i]), ok, audio?.speaker)
    }

    fun addToSrs() { s.current?.let { app.user.addCard(it.item.word); addedToSrs = true } }

    fun next() { s.index++; if (!s.finished) prepare() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NeutralSessionScreen(onBack: () -> Unit, onDone: (Int, Int) -> Unit) {
    val vm: NeutralVM = viewModel { NeutralVM() }
    val s = vm.s
    Scaffold(topBar = { AppBar(Mode.NEUTRAL.title, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SessionGate(s, onDone) { item ->
                LinearProgressIndicator(progress = { s.index.toFloat() / s.queue.size }, modifier = Modifier.fillMaxWidth())
                Text("${s.index + 1} / ${s.queue.size}   ·   acertos: ${s.correct}", style = MaterialTheme.typography.labelMedium)
                Gap(16)
                BigPlayButton(onClick = { vm.play() }, enabled = !vm.playing)
                if (item.item.audio.size > 1) TextButton(onClick = { vm.otherVoice() }) { Text("Outra voz") }
                Gap(8)
                Text("Qual pronúncia você ouviu?", style = MaterialTheme.typography.titleMedium)
                Text("Sílaba neutra: curta, fraca, sem marca de tom.", style = MaterialTheme.typography.bodySmall)
                Gap(12)
                item.options.forEachIndexed { i, opt ->
                    val mark = when {
                        vm.chosen == null -> null
                        i == item.answer -> CorrectGreen
                        i == vm.chosen -> WrongRed
                        else -> null
                    }
                    OutlinedButton(
                        onClick = { vm.choose(i) }, enabled = vm.chosen == null || mark != null,
                        border = if (mark != null) BorderStroke(3.dp, mark) else ButtonDefaults.outlinedButtonBorder,
                        colors = if (mark != null) ButtonDefaults.outlinedButtonColors(containerColor = mark.copy(alpha = 0.15f), disabledContentColor = MaterialTheme.colorScheme.onSurface)
                        else ButtonDefaults.outlinedButtonColors(),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(64.dp).testTag("neutral-option-$i"),
                    ) {
                        // plain text, no tone colours: colours would give the answer away
                        Text(opt.joinToString("") { it.marked }, fontSize = 26.sp)
                    }
                }
                vm.message?.let { Text(it, color = WrongRed) }
                Gap(12)
                if (vm.chosen != null) NeutralFeedback(vm, item)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NeutralFeedback(vm: NeutralVM, item: NeutralItem) {
    val ok = vm.chosen == item.answer
    val w = item.item.word
    val syls = item.item.syls
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (ok) "Correto! 对了！" else "Não foi dessa vez", color = if (ok) CorrectGreen else WrongRed, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Gap(8)
            Text(hanziText(w.simp, syls), fontSize = 44.sp)
            Text(pinyinText(syls), fontSize = 22.sp)
            HskBadge(w.hsk)
            Text(w.shortDefs, style = MaterialTheme.typography.bodyMedium)
            Gap(8)
            val n = syls.indexOfFirst { it.tone == 5 }
            Text(
                if (n > 0) {
                    val chars = Pinyin.charsPerSyl(w.simp, syls)
                    "A sílaba ${syls[n].marked} (${chars[n]}) é neutra. " + neutralPitchNote(syls[n - 1].tone)
                } else "Todas as sílabas têm tom cheio: a última dura tanto quanto as outras e tem contorno próprio.",
                style = MaterialTheme.typography.bodySmall,
            )
            Gap(4)
            vm.audio?.let { Text("Voz: ${it.speaker}", style = MaterialTheme.typography.labelSmall) }
            Gap(8)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { vm.play() }, label = { Text("Ouvir de novo") })
                AssistChip(onClick = { vm.addToSrs() }, enabled = !vm.addedToSrs, label = { Text(if (vm.addedToSrs) "Na revisão ✓" else "+ Revisão") })
            }
        }
    }
    Gap(12)
    Button(onClick = { vm.next() }, modifier = Modifier.fillMaxWidth()) { Text("Próxima") }
}
