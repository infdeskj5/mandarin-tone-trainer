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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import app.tonetrainer.data.Syl
import app.tonetrainer.practice.Mode
import app.tonetrainer.practice.PairCategory
import app.tonetrainer.practice.PairItem
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.FeedbackCard
import app.tonetrainer.ui.components.SessionHeader
import app.tonetrainer.ui.components.BigPlayButton
import app.tonetrainer.ui.components.Gap
import app.tonetrainer.ui.components.SmallPlay
import app.tonetrainer.ui.theme.CorrectGreen
import app.tonetrainer.ui.theme.WrongRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PairVM : ViewModel() {
    private val app = App.instance
    val s = SessionState<PairItem>()
    var category by mutableStateOf<PairCategory?>(null)
    var chosen by mutableStateOf<Syl?>(null)
    var voices by mutableStateOf<VoiceCycle?>(null)
    val audio: AudioRef? get() = voices?.current
    private var lastSpeaker: String? = null
    var playing by mutableStateOf(false)

    fun start(cat: PairCategory) {
        category = cat
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { app.generator.pairItems(app.prefs.sessionLength, cat) }
            s.queue.addAll(items); s.loading = false
            if (items.isEmpty()) s.error = "Sem pares para essa categoria." else prepare()
        }
    }

    private fun voices(syl: Syl): List<AudioRef> = app.audioIndex.forPinyin(syl.numbered).ifEmpty { listOfNotNull(app.audioIndex.syllable(syl.base, syl.tone)) }

    private fun prepare() {
        val it = s.current ?: return
        chosen = null
        voices = VoiceCycle(voices(it.target), avoidSpeaker = lastSpeaker)
        lastSpeaker = audio?.speaker
        if (app.prefs.autoPlay) play()
    }

    fun play() {
        val cycle = voices ?: return
        viewModelScope.launch { playing = true; if (app.player.playVoice(cycle)) lastSpeaker = audio?.speaker; playing = false }
    }

    private fun play(ref: AudioRef) {
        viewModelScope.launch { playing = true; runCatching { app.player.play(ref) }; playing = false }
    }

    fun otherVoice() { if (voices?.next() != null) play() }

    fun pickVoice(ref: AudioRef) { voices?.choose(ref); play() }

    fun playSyl(syl: Syl) { voices(syl).firstOrNull { it is AudioRef.Asset }?.let { play(it) } ?: voices(syl).firstOrNull()?.let { play(it) } }

    fun choose(o: Syl) {
        val item = s.current ?: return
        if (chosen != null) return
        chosen = o
        val ok = o.base == item.target.base
        s.record(ok, item)
        app.user.logAttempt(Mode.MINIMAL_PAIRS.key, item.target.numbered, item.target.base, o.base, ok, audio?.speaker)
    }

    fun next() { s.index++; if (!s.finished) prepare() }

    fun example(syl: Syl): String? = app.content.homophones(syl.numbered, 3).firstOrNull { it.simp.length == 1 }?.let { "${it.simp} — ${it.shortDefs}" }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PairSessionScreen(onBack: () -> Unit, onDone: (Int, Int) -> Unit) {
    val vm: PairVM = viewModel { PairVM() }
    val s = vm.s
    Scaffold(topBar = { AppBar(Mode.MINIMAL_PAIRS.title, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (vm.category == null) {
                Text("Escolha o contraste para treinar", style = MaterialTheme.typography.titleMedium)
                Gap(8)
                for (c in PairCategory.entries) OutlinedButton(onClick = { vm.start(c) }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(c.title) }
            } else SessionGate(s, onDone) { item ->
                SessionHeader(s.index, s.queue.size, s.correct, vm.category?.title)
                Gap(16)
                BigPlayButton(onClick = { vm.play() }, enabled = !vm.playing)
                vm.audio?.let { Text("Voz: ${it.speaker}", style = MaterialTheme.typography.labelSmall) }
                VoiceControls(vm.voices, item.target.marked, vm.playing, vm::otherVoice, vm::pickVoice)
                Gap(16)
                Text("Qual sílaba você ouviu?", style = MaterialTheme.typography.titleMedium)
                Gap(8)
                for (o in item.options) {
                    val isTarget = o.base == item.target.base
                    val color = when {
                        vm.chosen == null -> null
                        isTarget -> CorrectGreen
                        vm.chosen == o -> WrongRed
                        else -> null
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { vm.choose(o) },
                            modifier = Modifier.weight(1f).height(56.dp).padding(vertical = 3.dp),
                            colors = if (color != null) ButtonDefaults.outlinedButtonColors(containerColor = color.copy(alpha = 0.18f)) else ButtonDefaults.outlinedButtonColors(),
                        ) { Text(o.marked, fontSize = 24.sp, fontWeight = FontWeight.SemiBold) }
                        if (vm.chosen != null) SmallPlay(onClick = { vm.playSyl(o) })
                    }
                }
                if (vm.chosen != null) {
                    Gap(8)
                    val ok = vm.chosen!!.base == item.target.base
                    FeedbackCard(ok, if (ok) "Correto!" else "Era ${item.target.marked}") {
                        Gap(6)
                        vm.example(item.target)?.let { Text("Ex.: $it", style = MaterialTheme.typography.bodyMedium) }
                        Text("Toque ▶ ao lado de cada opção para comparar.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Gap(8)
                    Button(onClick = { vm.next() }, modifier = Modifier.fillMaxWidth()) { Text("Próxima") }
                }
            }
        }
    }
}
