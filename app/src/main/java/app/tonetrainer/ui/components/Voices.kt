package app.tonetrainer.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tonetrainer.App
import app.tonetrainer.audio.AudioRef
import app.tonetrainer.audio.VoiceCycle

/**
 * "Outra voz" and "Vozes" under a play button. "Outra voz" goes to the next voice
 * not yet heard; "Vozes" opens the list of the word's recordings and their sources.
 */
@Composable
fun VoiceControls(
    cycle: VoiceCycle?,
    word: String?,
    playing: Boolean,
    onOther: () -> Unit,
    onPick: (AudioRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    cycle ?: return
    if (cycle.all.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (cycle.size > 1) AssistChip(
            onClick = onOther, enabled = !playing,
            label = { Text("Outra voz") },
            leadingIcon = { Icon(Icons.Filled.Refresh, null, Modifier.size(AssistChipDefaults.IconSize)) },
            modifier = Modifier.testTag("other-voice"),
        )
        AssistChip(
            onClick = { open = true },
            label = { Text(voicesLabel(cycle)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, null, Modifier.size(AssistChipDefaults.IconSize)) },
            modifier = Modifier.testTag("voice-list"),
        )
    }
    if (open) VoiceSheet(cycle, word, playing, onPick) { open = false }
}

private fun voicesLabel(cycle: VoiceCycle) = if (cycle.size == 1) "1 voz" else "${cycle.size} vozes"

/** The voices of a word, one card per speaker in the order "Outra voz" plays them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSheet(cycle: VoiceCycle, word: String?, playing: Boolean, onPick: (AudioRef) -> Unit, onDismiss: () -> Unit) {
    val index = App.instance.audioIndex
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val recordings = cycle.all.size
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text("Vozes" + (word?.let { " de $it" } ?: ""), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                voicesLabel(cycle) + (if (recordings != cycle.size) " · $recordings gravações" else "") + ". Toque para ouvir." +
                    if (cycle.size > 1) " “Outra voz” passa por todas antes de repetir." else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Gap(12)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                items(cycle.voices, key = { it.speaker }) { voice ->
                    val origin = remember(voice.speaker) { index.origin(voice.refs.first()) }
                    VoiceCard(voice, origin, word, cycle.current, cycle::heard, playing, onPick)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceCard(
    voice: VoiceCycle.Voice, origin: String, word: String?, currentRef: AudioRef?,
    heard: (AudioRef) -> Boolean, playing: Boolean, onPick: (AudioRef) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val current = voice.refs.any { it.key == currentRef?.key }
    val wasHeard = voice.refs.any(heard)
    // Several recordings become chips to choose from; a single one of another word is noted in text.
    val labels = voice.refs.map { recordingLabel(it, word) }
    val showRecordings = voice.refs.size > 1
    Surface(
        onClick = { onPick(if (current) currentRef!! else voice.refs.first()) }, enabled = !playing,
        shape = MaterialTheme.shapes.large,
        color = if (current) scheme.primary.copy(alpha = 0.10f) else scheme.surfaceContainerHigh,
        border = if (current) BorderStroke(1.5.dp, scheme.primary.copy(alpha = 0.6f)) else null,
        modifier = Modifier.fillMaxWidth().testTag("voice-row"),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                    Text(voice.speaker.take(1).uppercase(), color = scheme.onSecondaryContainer, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                HGap(12)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(voice.speaker, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (current) Text("  · voz atual", style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                        else if (wasHeard) {
                            HGap(6)
                            Icon(Icons.Filled.Check, "Já ouvida", tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            Text(" ouvida", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    if (origin.isNotEmpty()) Text(origin, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    val only = labels.first()
                    if (!showRecordings && only != null) Text(
                        if (only == SYLLABLE) "Sílaba gravada isolada" else "Gravação de $only (mesma pronúncia)",
                        style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
                    )
                }
                HGap(8)
                Icon(Icons.Filled.PlayArrow, "Ouvir", tint = scheme.primary)
            }
            if (showRecordings) {
                Gap(8)
                Text(
                    if (labels.any { it != null && it != SYLLABLE }) "Gravações de palavras com a mesma pronúncia:" else "Gravação:",
                    style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 52.dp),
                )
                FlowRow(Modifier.padding(start = 52.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    voice.refs.forEachIndexed { i, ref ->
                        FilterChip(
                            selected = ref.key == currentRef?.key, enabled = !playing,
                            onClick = { onPick(ref) },
                            label = { Text(labels[i] ?: word ?: "esta palavra") },
                            leadingIcon = if (heard(ref)) {
                                { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                            } else null,
                        )
                    }
                }
            }
        }
    }
}

private const val SYLLABLE = "sílaba isolada"

/** What a recording says, when it is not the word itself: a homophone, or the syllable alone. */
private fun recordingLabel(ref: AudioRef, word: String?): String? {
    if (ref is AudioRef.Asset) return SYLLABLE
    val rec = VoiceCycle.recordedWord(ref) ?: return null
    return if (rec == word) null else rec
}
