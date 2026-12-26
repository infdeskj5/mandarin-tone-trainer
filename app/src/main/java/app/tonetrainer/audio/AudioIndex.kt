package app.tonetrainer.audio

import app.tonetrainer.data.ContentDb
import app.tonetrainer.data.NativeAudioDb
import app.tonetrainer.data.Pinyin
import app.tonetrainer.data.Prefs
import app.tonetrainer.data.Speaker

/**
 * Finds native recordings for a pronunciation. Every source in here is unambiguous
 * (one reading per recorded word), so a recording can be reused for any word with an
 * identical numbered pinyin (homophones).
 */
class AudioIndex(private val content: ContentDb, private val native: NativeAudioDb, private val prefs: Prefs) {
    @Volatile private var byPinyin: Map<String, List<AudioRef>> = emptyMap()
    @Volatile var speakers: List<Speaker> = emptyList(); private set
    @Volatile private var builtFor = -1

    @Synchronized
    fun rebuild() {
        val sp = content.speakers().filter { it.kind != "sentence" } + native.speakers()
        speakers = sp
        val enabled = sp.filter { prefs.speakerEnabled(it) }.map { it.kind to it.name }.toSet()
        val m = HashMap<String, MutableList<AudioRef>>()
        // Streamed word recordings: Yue Tan (audio-cmn) and the Lingua Libre speakers
        if (prefs.allowOnline) {
            for (wa in content.wordAudio) {
                if (("word" to wa.speaker) !in enabled) continue
                m.getOrPut(wa.pinyin) { ArrayList(2) }.add(AudioRef.Remote(wa.url, wa.speaker, wa.simp))
            }
        }
        if (("syllable" to "Chen Wang") in enabled) {
            for ((py, asset) in content.syllableAssets) m.getOrPut(py) { ArrayList(2) }.add(AudioRef.Asset(asset, "Chen Wang"))
        }
        for (c in native.index()) {
            if (("imported" to c.speaker) !in enabled) continue
            m.getOrPut(c.pinyin) { ArrayList(2) }.add(AudioRef.Clip(c.id, c.speaker, c.word))
        }
        byPinyin = m
        builtFor = prefs.audioVersion
    }

    @Synchronized private fun ensure() { if (builtFor != prefs.audioVersion) rebuild() }

    fun forPinyin(pinyin: String): List<AudioRef> { ensure(); return byPinyin[pinyin].orEmpty() }

    fun has(pinyin: String) = forPinyin(pinyin).isNotEmpty()

    /** Separate syllables played one after another (no sandhi), used only as a fallback. */
    fun syllableSequence(pinyin: String): AudioRef? {
        val parts = Pinyin.parse(pinyin).map { s ->
            val t = if (s.tone == 5) 1 else s.tone
            content.syllableAssets["${Pinyin.coreBase(s.base)}$t"]?.let { AudioRef.Asset(it, "Chen Wang") } ?: return null
        }
        return if (parts.isEmpty()) null else AudioRef.Seq(parts, "sílabas isoladas")
    }

    fun syllable(base: String, tone: Int): AudioRef? =
        content.syllableAssets["$base$tone"]?.let { AudioRef.Asset(it, "Chen Wang") }

    val pinyinKeys: Set<String> get() { ensure(); return byPinyin.keys }

    /** Where a recording comes from and its license, for the list of voices. */
    fun origin(ref: AudioRef): String {
        val kind = when (ref) {
            is AudioRef.Remote -> "word"
            is AudioRef.Asset -> "syllable"
            is AudioRef.Clip -> "imported"
            is AudioRef.Seq -> return "Sílabas gravadas uma a uma (audio-cmn, Chen Wang), sem a melodia natural da palavra"
        }
        ensure()
        val s = speakers.firstOrNull { it.kind == kind && it.name == ref.speaker }
            ?: return if (kind == "imported") "Banco de áudio importado" else ""
        return when (kind) {
            "imported" -> "Banco de áudio importado · ${s.license}"
            // "audio-cmn (Yue Tan, Nicolas Vion, Hugo Lopez) — palavras HSK" → "audio-cmn"
            else -> "${s.note.substringBefore(" — ").let { if (it.startsWith("audio-cmn")) "audio-cmn" else it }} · ${s.license}"
        }
    }
}
