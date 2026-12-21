package app.tonetrainer.data

/**
 * Tone-sandhi aware grading. The dictionary stores citation tones; native speech
 * realises some of them differently. Both the citation tone and the realised
 * (surface) tone are accepted.
 *
 *  - 3 + 3  -> 2 + 3  (in a run of third tones every one except the last may be 2)
 *  - 不 bù  -> bú before a 4th tone (and before a neutral syllable whose citation tone is 4)
 *  - 一 yī  -> yí before a 4th tone, yì before 1st/2nd/3rd
 */
object Sandhi {
    data class Unit(val syl: Syl, val char: String, val boundaryAfter: Boolean = false)

    fun acceptable(units: List<Unit>): List<Set<Int>> {
        val sets = units.map { mutableSetOf(it.syl.tone) }
        // third-tone runs (not across punctuation)
        var i = 0
        while (i < units.size) {
            if (units[i].syl.tone == 3) {
                var j = i
                while (j + 1 < units.size && units[j + 1].syl.tone == 3 && !units[j].boundaryAfter) j++
                for (k in i until j) sets[k].add(2)
                i = j + 1
            } else i++
        }
        for (k in units.indices) {
            val u = units[k]
            val next = units.getOrNull(k + 1)?.takeIf { !u.boundaryAfter } ?: continue
            when (u.char) {
                "不" -> if (u.syl.base == "bu" && next.syl.tone == 4) sets[k].add(2)
                "一" -> if (u.syl.base == "yi" && u.syl.tone == 1) {
                    if (next.syl.tone == 4 || (next.syl.tone == 5 && next.char == "个")) sets[k].add(2)
                    else if (next.syl.tone in 1..3) sets[k].add(4)
                }
            }
        }
        return sets
    }

    fun forWord(word: String, syls: List<Syl>): List<Set<Int>> {
        val chars = Pinyin.charsPerSyl(word, syls)
        return acceptable(syls.mapIndexed { i, s -> Unit(s, chars[i]) })
    }

    /** The tones a native speaker actually produces (first sandhi option), for display. */
    fun surface(word: String, syls: List<Syl>): List<Syl> {
        val sets = forWord(word, syls)
        return syls.mapIndexed { i, s -> val alt = sets[i] - s.tone; if (alt.isNotEmpty()) Syl(s.base, alt.min()) else s }
    }

    /** Explanation of the sandhi rules that applied, in Portuguese, or null. */
    fun explain(word: String, syls: List<Syl>): String? {
        val chars = Pinyin.charsPerSyl(word, syls)
        val notes = mutableListOf<String>()
        for (i in 0 until syls.size - 1) {
            if (syls[i].tone == 3 && syls[i + 1].tone == 3) { notes += "3º + 3º → 2º + 3º"; break }
        }
        chars.forEachIndexed { i, c ->
            val n = syls.getOrNull(i + 1) ?: return@forEachIndexed
            if (c == "不" && syls[i].base == "bu" && n.tone == 4) notes += "不 antes do 4º tom → bú"
            if (c == "一" && syls[i].base == "yi" && syls[i].tone == 1)
                notes += if (n.tone == 4 || n.tone == 5) "一 antes do 4º tom → yí" else "一 antes de 1º/2º/3º → yì"
        }
        return notes.distinct().takeIf { it.isNotEmpty() }?.joinToString("; ")
    }
}
