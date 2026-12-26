package app.tonetrainer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tonetrainer.App
import app.tonetrainer.audio.VoiceCycle
import app.tonetrainer.audio.playVoice
import app.tonetrainer.ui.components.VoiceSheet
import app.tonetrainer.data.Word
import app.tonetrainer.ui.components.AppBar
import app.tonetrainer.ui.components.HskBadge
import app.tonetrainer.ui.components.SmallPlay
import app.tonetrainer.ui.components.hanziText
import app.tonetrainer.ui.components.pinyinText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DictionaryScreen(onBack: () -> Unit) {
    val app = App.instance
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Word>>(emptyList()) }
    var keys by remember { mutableStateOf(app.user.cardKeys()) }
    var mine by remember { mutableStateOf<List<Word>>(emptyList()) }
    var bulk by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query) {
        delay(250)
        results = withContext(Dispatchers.IO) { app.content.search(query) }
    }
    LaunchedEffect(tab, keys) {
        if (tab == 1) mine = withContext(Dispatchers.IO) { app.user.allCards().map { Word(it.simp, it.simp, it.pinyin, it.defs, app.content.hskOf(it.simp)) } }
    }
    fun toggle(w: Word) {
        if (w.key in keys) app.user.removeCard(w.simp, w.pinyin) else app.user.addCard(w)
        keys = app.user.cardKeys()
    }
    // One cycle per word: each tap on ▶ plays the next voice not yet heard.
    val cycles = remember { HashMap<String, VoiceCycle>() }
    var playing by remember { mutableStateOf(false) }
    var sheetFor by remember { mutableStateOf<Word?>(null) }
    fun cycleOf(w: Word) = cycles.getOrPut(w.key) {
        VoiceCycle(app.audioIndex.forPinyin(w.pinyin).ifEmpty { listOfNotNull(app.audioIndex.syllableSequence(w.pinyin)) }, w.simp)
    }
    fun playCurrent(cycle: VoiceCycle) {
        scope.launch { playing = true; app.player.playVoice(cycle); playing = false }
    }
    fun play(w: Word) {
        val cycle = cycleOf(w)
        if (cycle.current?.let(cycle::heard) == true) cycle.next()
        playCurrent(cycle)
    }

    Scaffold(topBar = { AppBar("Dicionário", onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Buscar") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Minhas palavras (${keys.size})") })
            }
            if (tab == 0) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text("汉字, pinyin (ni3hao3, nǐhǎo, nihao) ou inglês") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { bulk = true }) { Text("Adicionar um nível HSK inteiro") }
                }
                info?.let { Text(it, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall) }
                WordList(results, keys, ::toggle, ::play) { sheetFor = it }
            } else {
                if (mine.isEmpty()) Text("Nenhuma palavra ainda. Busque e toque em “+”.", Modifier.padding(16.dp))
                WordList(mine, keys, ::toggle, ::play) { sheetFor = it }
            }
        }
    }
    sheetFor?.let { w ->
        val cycle = cycleOf(w)
        VoiceSheet(cycle, w.simp, playing, onPick = { cycle.choose(it); playCurrent(cycle) }) { sheetFor = null }
    }
    if (bulk) {
        AlertDialog(
            onDismissRequest = { bulk = false },
            confirmButton = { TextButton(onClick = { bulk = false }) { Text("Cancelar") } },
            title = { Text("Adicionar à revisão") },
            text = {
                Column {
                    Text("Adiciona todas as palavras do nível escolhido. As novas entram aos poucos (limite diário nas configurações).")
                    for (lv in 1..app.prefs.maxHskLevel) TextButton(onClick = {
                        bulk = false
                        scope.launch {
                            val n = withContext(Dispatchers.IO) {
                                app.user.addCards(app.content.hskWords(lv).filter { it.hsk == lv }.distinctBy { it.key })
                            }
                            info = "$n palavras do ${app.prefs.hskName(lv)} adicionadas."
                            keys = app.user.cardKeys()
                        }
                    }) { Text(app.prefs.hskName(lv) ?: "HSK $lv") }
                }
            },
        )
    }
}

@Composable
private fun WordList(words: List<Word>, keys: Set<String>, toggle: (Word) -> Unit, play: (Word) -> Unit, showVoices: (Word) -> Unit) {
    val app = App.instance
    LazyColumn(Modifier.fillMaxSize()) {
        items(words, key = { it.key }) { w ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(hanziText(w.simp, w.syls), fontSize = 26.sp)
                        if (w.trad != w.simp) Text(w.trad, fontSize = 16.sp, color = MaterialTheme.colorScheme.outline)
                        HskBadge(w.hsk)
                    }
                    Text(pinyinText(w.syls), fontSize = 16.sp)
                    Text(w.shortDefs, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    if (w.nread > 1) Text("${w.nread} pronúncias possíveis", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
                val hasAudio = remember(w.key) { app.audioIndex.has(w.pinyin) || app.audioIndex.syllableSequence(w.pinyin) != null }
                SmallPlay(onClick = { play(w) }, enabled = hasAudio)
                IconButton(
                    onClick = { showVoices(w) }, enabled = hasAudio,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                ) { Icon(Icons.AutoMirrored.Filled.List, "Vozes") }
                TextButton(onClick = { toggle(w) }) { Text(if (w.key in keys) "✓" else "+", fontSize = 22.sp) }
            }
            HorizontalDivider()
        }
    }
}
