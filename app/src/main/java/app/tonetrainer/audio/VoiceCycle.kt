package app.tonetrainer.audio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

/**
 * The recordings of one word, in the order "Outra voz" goes through them: every
 * speaker once before any speaker repeats. A speaker with several recordings (the
 * word itself and homophones) gives the word's own recording first and the next
 * one on each later round. Picking a voice from the list counts as playing it.
 */
class VoiceCycle(
    refs: List<AudioRef>,
    word: String? = null,
    avoidSpeaker: String? = null,
    random: Random = Random.Default,
) {
    class Voice(val speaker: String, val refs: List<AudioRef>)

    /** One entry per speaker; the one heard on the previous item goes last. */
    val voices: List<Voice> = refs.distinctBy { it.key }.groupBy { it.speaker }.map { (speaker, list) ->
        val own = list.filter { recordedWord(it).let { w -> w == null || w == word } }
        Voice(speaker, own.shuffled(random) + (list - own.toSet()).shuffled(random))
    }.shuffled(random).sortedBy { it.speaker == avoidSpeaker && refs.any { r -> r.speaker != avoidSpeaker } }

    /** Every recording, grouped by speaker in cycle order. */
    val all: List<AudioRef> get() = voices.flatMap { it.refs }

    var current: AudioRef? by mutableStateOf(null); private set

    private var pos = -1
    private val visits = IntArray(voices.size)
    private val round = HashSet<Int>()

    init { if (voices.isNotEmpty()) land(0) }

    val size get() = voices.size

    private val heardKeys = mutableStateMapOf<String, Boolean>()

    /** Records that [ref] was played, for the ✓ in the list of voices. */
    fun markHeard(ref: AudioRef) { heardKeys[ref.key] = true }
    fun heard(ref: AudioRef) = heardKeys[ref.key] == true

    /** The next speaker not yet heard in this round; a new round starts once all were heard. */
    fun next(): AudioRef? {
        if (voices.isEmpty()) return null
        val n = voices.size
        for (step in 1 until n) {
            val i = (pos + step) % n
            if (i !in round) return land(i)
        }
        round.clear()
        return land((pos + 1) % n)
    }

    /** Makes [ref] the current voice, as when it is picked from the list. */
    fun choose(ref: AudioRef) {
        val i = voices.indexOfFirst { v -> v.refs.any { it.key == ref.key } }
        if (i < 0) return
        if (round.size >= voices.size) round.clear()
        pos = i; round.add(i); current = ref
        val k = voices[i].refs.indexOfFirst { it.key == ref.key }
        visits[i] = k + 1
    }

    private fun land(i: Int): AudioRef {
        pos = i; round.add(i)
        val v = voices[i]
        val ref = v.refs[visits[i] % v.refs.size]
        visits[i]++
        current = ref
        return ref
    }

    companion object {
        fun recordedWord(ref: AudioRef): String? = when (ref) {
            is AudioRef.Clip -> ref.recordedWord
            is AudioRef.Remote -> ref.recordedWord
            else -> null
        }
    }
}

/**
 * Plays the cycle's current voice. If it cannot be played (offline, a missing file),
 * moves on through the other recordings until one plays. True if one did.
 */
suspend fun AudioPlayer.playVoice(cycle: VoiceCycle, speed: Float = 1f): Boolean {
    repeat(cycle.all.size) {
        val ref = cycle.current ?: return false
        try {
            play(ref, speed)
            cycle.markHeard(ref)
            return true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            if (cycle.all.size > 1) cycle.next()
        }
    }
    return false
}
