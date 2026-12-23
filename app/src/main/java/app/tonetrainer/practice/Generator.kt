package app.tonetrainer.practice

import app.tonetrainer.App
import app.tonetrainer.audio.AudioRef
import app.tonetrainer.data.Pinyin
import app.tonetrainer.data.Sentence
import app.tonetrainer.data.Syl
import app.tonetrainer.data.Word
import kotlin.random.Random

enum class Mode(val title: String, val subtitle: String, val key: String) {
    WORD_TONES("Adivinhe os tons", "Ouça uma palavra e marque o tom de cada sílaba", "word"),
    SYLLABLE_CHOICE("Escolha a sílaba", "Cada coluna traz a sílaba nos 5 tons", "syl"),
    SENTENCE("Tons em frases", "Ouça uma frase nativa, marque os tons e descubra o sentido", "sent"),
    MINIMAL_PAIRS("Sons parecidos", "shen × sheng, zh × z, b × p…", "pair"),
    NEUTRAL("Tom neutro", "Ouça e descubra se há sílaba neutra: xiānsheng × xiānshēng", "neut"),
    TYPING("Digite o pinyin", "Escreva o pinyin exato com tons (difícil)", "type"),
    SRS("Revisão espaçada", "Lembre os tons de palavras do seu dicionário", "srs"),
}

data class WordItem(val word: Word, val audio: List<AudioRef>) {
    val syls: List<Syl> get() = word.syls
    val pattern: String get() = syls.joinToString("") { "${it.tone}" }
}

/** Neutral-tone drill: which of two pronunciations was heard (one with a neutral syllable, one without). */
data class NeutralItem(val item: WordItem, val options: List<List<Syl>>, val answer: Int) {
    val hasNeutral: Boolean get() = item.syls.any { it.tone == 5 }
}

data class PairItem(val target: Syl, val options: List<Syl>, val category: PairCategory)

enum class PairCategory(val title: String) {
    ALL("Todos"),
    NASAL("-n × -ng"),
    SIBILANT("zh ch sh × z c s × j q x"),
    ASPIRATION("aspiradas: b×p d×t g×k"),
    LNR("l × n × r, f × h"),
    VOWELS("vogais: u×ü, ou×uo, ai×ei"),
}

class Generator(private val app: App) {
    private val rnd = Random(System.nanoTime())
    private var cachedLevel = ""
    private var cachedWords: List<Word> = emptyList()

    private var sentenceCache: Pair<String, List<Sentence>>? = null

    @Synchronized
    private fun allSentences(level: Int): List<Sentence> {
        val key = "${app.prefs.hskVersion}:$level"
        sentenceCache?.let { (k, list) -> if (k == key) return list }
        return app.content.sentences(level).also { sentenceCache = key to it }
    }

    private fun hskWords(): List<Word> {
        val lv = app.prefs.hskLevel
        val key = "${app.prefs.hskVersion}:$lv"
        if (key != cachedLevel) {
            cachedWords = app.content.hskWords(lv).distinctBy { it.key }
            cachedLevel = key
        }
        return cachedWords
    }

    /** Words of the selected HSK range that have at least one enabled native recording. */
    fun wordPool(): List<WordItem> = hskWords().mapNotNull { w ->
        if (w.syls.any { it.base.isEmpty() }) return@mapNotNull null
        // a lone neutral syllable (们, 呀) has no neighbour to be heard against
        if (w.syls.size == 1 && w.syls[0].tone == 5) return@mapNotNull null
        val audio = app.audioIndex.forPinyin(w.pinyin)
        if (audio.isEmpty()) null else WordItem(w, audio)
    }

    private fun toneModes() = listOf(Mode.WORD_TONES.key, Mode.SYLLABLE_CHOICE.key, Mode.TYPING.key)

    /** Error rate per tone pattern (e.g. "23"), Laplace-smoothed. */
    fun patternErrors(): Map<String, Double> {
        val agg = HashMap<String, IntArray>()
        for (a in app.user.attempts(toneModes(), 3000)) {
            val s = agg.getOrPut(a.expected) { IntArray(2) }
            s[0]++; if (!a.correct) s[1]++
        }
        return agg.mapValues { (_, v) -> (v[1] + 1.0) / (v[0] + 2.0) }
    }

    /** Share of 1-, 2- and 3+-syllable items, adapted to recent accuracy (a simple staircase). */
    private fun lengthMix(): DoubleArray {
        when (app.prefs.syllableMode) {
            1 -> return doubleArrayOf(1.0, 0.0, 0.0)
            2 -> return doubleArrayOf(0.0, 1.0, 0.0)
            3 -> return doubleArrayOf(0.0, 0.0, 1.0)
        }
        val recent = app.user.attempts(toneModes(), 400)
        fun acc(len: Int): Pair<Int, Double> {
            val xs = recent.filter { if (len == 3) it.expected.length >= 3 else it.expected.length == len }.take(40)
            return xs.size to if (xs.isEmpty()) 0.0 else xs.count { it.correct }.toDouble() / xs.size
        }
        val (n1, a1) = acc(1)
        val (n2, a2) = acc(2)
        return when {
            n1 < 20 || a1 < 0.75 -> doubleArrayOf(0.7, 0.3, 0.0)
            n2 < 20 || a2 < 0.75 -> doubleArrayOf(0.2, 0.65, 0.15)
            else -> doubleArrayOf(0.1, 0.5, 0.4)
        }
    }

    fun wordItems(n: Int): List<WordItem> {
        val pool = wordPool()
        if (pool.isEmpty()) return emptyList()
        val errors = patternErrors()
        val mix = lengthMix()
        val buckets = listOf(
            pool.filter { it.syls.size == 1 }, pool.filter { it.syls.size == 2 }, pool.filter { it.syls.size >= 3 },
        )
        val out = ArrayList<WordItem>()
        val used = HashSet<String>()
        repeat(n) {
            var b = pickIndex(mix.toList())
            if (buckets[b].isEmpty()) b = buckets.indexOfFirst { it.isNotEmpty() }
            val candidates = buckets[b].filter { it.word.key !in used }.ifEmpty { buckets[b] }
            // weight: error-prone tone patterns come up more often (targeted practice)
            val item = weighted(candidates) { 0.5 + 2.0 * (errors[it.pattern] ?: 0.5) }
            used += item.word.key
            out += item
        }
        return out
    }

    fun sentences(n: Int): List<Sentence> {
        val enabled = app.content.speakers().filter { it.kind == "sentence" && app.prefs.speakerEnabled(it) }.map { it.name }.toSet()
        if (!app.prefs.allowOnline) return emptyList()
        val seen = app.user.attempts(listOf(Mode.SENTENCE.key), 5000).map { it.expected }.toSet()
        val all = allSentences(app.prefs.hskLevel).filter { it.speaker in enabled }
        val fresh = all.filter { "s${it.id}" !in seen }.shuffled(rnd)
        val old = all.filter { "s${it.id}" in seen }.shuffled(rnd)
        return (fresh + old).take(n)
    }

    /** Distractor translations for the meaning question. */
    fun translationDistractors(s: Sentence, k: Int = 3): List<String> =
        allSentences(app.prefs.hskLevel).asSequence()
            .filter { it.id != s.id && it.translation.isNotBlank() && it.translation != s.translation }
            .shuffled(rnd).map { it.translation }.distinct().take(k).toList()

    // ------------------------------------------------------------- neutral tone
    private fun citationTone(char: String, base: String): Int? =
        app.content.wordsBySimp(char).firstNotNullOfOrNull { w -> w.syls.singleOrNull()?.takeIf { it.base == base && it.tone in 1..4 }?.tone }

    /**
     * Half the items have an obligatory neutral syllable (contrasted with its citation tone),
     * half have none (contrasted with a neutral last syllable). Optional neutral words are
     * left out: their recordings may use either pronunciation.
     */
    fun neutralItems(n: Int): List<NeutralItem> {
        val pool = wordPool().filter { it.syls.size in 2..3 }
        val withNeutral = pool.mapNotNull { wi ->
            val syls = wi.syls
            val idx = syls.indices.filter { syls[it].tone == 5 }
            if (idx.isEmpty() || idx.any { !app.neutral.isObligatory(wi.word.simp, syls, it) }) return@mapNotNull null
            val chars = Pinyin.charsPerSyl(wi.word.simp, syls)
            val alt = syls.mapIndexed { i, s -> if (s.tone == 5) Syl(s.base, citationTone(chars[i].take(1), s.base) ?: return@mapNotNull null) else s }
            wi to alt
        }
        val without = pool.filter { wi -> wi.syls.none { it.tone == 5 } }.map { wi ->
            wi to wi.syls.mapIndexed { i, s -> if (i == wi.syls.lastIndex) Syl(s.base, 5) else s }
        }
        if (withNeutral.isEmpty() || without.isEmpty()) return emptyList()
        val errors = HashMap<String, IntArray>()
        for (a in app.user.attempts(listOf(Mode.NEUTRAL.key), 2000)) {
            val e = errors.getOrPut(a.expected) { IntArray(2) }; e[0]++; if (!a.correct) e[1]++
        }
        val used = HashSet<String>()
        return (0 until n).map { k ->
            val src = if (k % 2 == 0) withNeutral else without
            val cands = src.filter { it.first.word.key !in used }.ifEmpty { src }
            // patterns (e.g. "35") that were missed come up more often
            val (wi, alt) = weighted(cands) { (w, _) -> errors[w.pattern]?.let { 0.5 + 2.0 * (it[1] + 1.0) / (it[0] + 2.0) } ?: 1.0 }
            used += wi.word.key
            val opts = listOf(wi.syls, alt).shuffled(rnd)
            NeutralItem(wi, opts, opts.indexOf(wi.syls))
        }.shuffled(rnd)
    }

    // ------------------------------------------------------------- minimal pairs
    private val bases get() = app.content.syllableAssets.keys.map { it.dropLast(1) }.toSet()

    fun contrasts(base: String, cat: PairCategory): List<String> {
        val (ini, fin) = Pinyin.split(base)
        val out = LinkedHashSet<String>()
        fun ini(vararg groups: List<String>) {
            for (g in groups) if (ini in g) for (o in g) if (o != ini) out += o + fin
        }
        fun fin(vararg groups: List<String>) {
            for (g in groups) if (fin in g) for (o in g) if (o != fin) out += ini + o
        }
        val all = cat == PairCategory.ALL
        if (all || cat == PairCategory.NASAL) fin(
            listOf("an", "ang"), listOf("en", "eng"), listOf("in", "ing"), listOf("ian", "iang"), listOf("uan", "uang"),
        )
        if (all || cat == PairCategory.SIBILANT) {
            ini(listOf("zh", "z"), listOf("ch", "c"), listOf("sh", "s"))
            when (base) {
                "ji" -> out += listOf("zhi", "zi"); "qi" -> out += listOf("chi", "ci"); "xi" -> out += listOf("shi", "si")
                "zhi" -> out += "ji"; "chi" -> out += "qi"; "shi" -> out += "xi"
            }
        }
        if (all || cat == PairCategory.ASPIRATION) ini(
            listOf("b", "p"), listOf("d", "t"), listOf("g", "k"), listOf("z", "c"), listOf("zh", "ch"), listOf("j", "q"),
        )
        if (all || cat == PairCategory.LNR) ini(listOf("l", "n"), listOf("r", "l"), listOf("f", "h"))
        if (all || cat == PairCategory.VOWELS) {
            if (ini == "l" || ini == "n") fin(listOf("u", "v"), listOf("ue", "ve"))
            fin(listOf("ou", "uo"), listOf("ai", "ei"))
        }
        return out.filter { it in bases && it != base }
    }

    fun pairItems(n: Int, cat: PairCategory): List<PairItem> {
        val syls = app.content.syllableAssets.keys.map { Syl(it.dropLast(1), it.last() - '0') }
        val candidates = syls.mapNotNull { s ->
            val opts = contrasts(s.base, cat).filter { "${it}${s.tone}" in app.content.syllableAssets }
            if (opts.isEmpty()) null else s to opts
        }
        if (candidates.isEmpty()) return emptyList()
        val errors = HashMap<String, IntArray>()
        for (a in app.user.attempts(listOf(Mode.MINIMAL_PAIRS.key), 2000)) {
            val e = errors.getOrPut(a.expected) { IntArray(2) }; e[0]++; if (!a.correct) e[1]++
        }
        return (0 until n).map {
            val (t, opts) = weighted(candidates) { (s, _) -> errors[s.base]?.let { 0.5 + 2.0 * (it[1] + 1.0) / (it[0] + 2.0) } ?: 1.0 }
            val chosen = opts.shuffled(rnd).take(3).map { Syl(it, t.tone) }
            PairItem(t, (chosen + t).shuffled(rnd), cat)
        }
    }

    // -------------------------------------------------------------------- utils
    private fun pickIndex(weights: List<Double>): Int {
        val total = weights.sum()
        var r = rnd.nextDouble() * total
        for ((i, w) in weights.withIndex()) { r -= w; if (r <= 0) return i }
        return weights.lastIndex
    }

    fun <T> weighted(xs: List<T>, w: (T) -> Double): T {
        val ws = xs.map(w)
        return xs[pickIndex(ws)]
    }

    fun <T> pick(xs: List<T>): T = xs[rnd.nextInt(xs.size)]
}
