package app.tonetrainer.data

/** One pinyin syllable. [base] uses "v" for ü and may end in "r" (erhua); tone 1..5 (5 = neutral). */
data class Syl(val base: String, val tone: Int) {
    val marked: String get() = Pinyin.mark(base, tone)
    val numbered: String get() = "$base$tone"
    override fun toString() = numbered
}

object Pinyin {
    val INITIALS = listOf("zh", "ch", "sh", "b", "p", "m", "f", "d", "t", "n", "l", "g", "k", "h",
        "j", "q", "x", "r", "z", "c", "s", "y", "w")

    private val MARKS = mapOf(
        'a' to "āáǎà", 'e' to "ēéěè", 'i' to "īíǐì", 'o' to "ōóǒò", 'u' to "ūúǔù", 'v' to "ǖǘǚǜ",
    )
    private val UNMARK: Map<Char, Pair<Char, Int>> = buildMap {
        MARKS.forEach { (v, s) -> s.forEachIndexed { i, c -> put(c, v to i + 1) } }
        put('ü', 'v' to 5)
    }

    /** "ni3 hao3" -> [Syl(ni,3), Syl(hao,3)] */
    fun parse(numbered: String): List<Syl> = numbered.trim().split(' ').filter { it.isNotEmpty() }.map {
        val t = it.last()
        if (t in '1'..'5') Syl(it.dropLast(1), t - '0') else Syl(it, 5)
    }

    fun toNumbered(syls: List<Syl>) = syls.joinToString(" ") { it.numbered }

    fun mark(base: String, tone: Int): String {
        val b = base
        if (tone !in 1..4) return b.replace('v', 'ü')
        val idx = when {
            b.contains('a') -> b.indexOf('a')
            b.contains('e') -> b.indexOf('e')
            b.contains("ou") -> b.indexOf('o')
            else -> b.indexOfLast { it in "iouv" }
        }
        if (idx < 0) return b.replace('v', 'ü')
        val marked = MARKS[b[idx]]!![tone - 1]
        return (b.substring(0, idx) + marked + b.substring(idx + 1)).replace('v', 'ü')
    }

    fun marked(numbered: String) = parse(numbered).joinToString(" ") { it.marked }

    /** The syllable without erhua, used to find the bundled syllable recording. */
    fun coreBase(base: String) = if (base.length > 2 && base.endsWith("r")) base.dropLast(1) else base

    /** Normalises a typed syllable: "shēng" / "sheng1" / "lü4" / "lv4" / "le" -> Syl, or null. */
    fun parseTyped(token: String): Syl? {
        var t = token.trim().lowercase().replace("u:", "v")
        if (t.isEmpty()) return null
        var tone = 0
        val sb = StringBuilder()
        for (c in t) {
            val un = UNMARK[c]
            when {
                un != null -> { sb.append(un.first); if (un.second in 1..4) tone = un.second }
                c in '1'..'5' -> tone = c - '0'
                c in 'a'..'z' -> sb.append(c)
                else -> return null
            }
        }
        t = sb.toString()
        if (t.isEmpty()) return null
        return Syl(t, if (tone == 0) 5 else tone)
    }

    /** Splits a syllable into (initial, final). */
    fun split(base: String): Pair<String, String> {
        val ini = INITIALS.firstOrNull { base.startsWith(it) && base.length > it.length } ?: ""
        return ini to base.removePrefix(ini)
    }

    /** Maps each syllable to its characters (erhua 儿 is attached to the preceding syllable). */
    fun charsPerSyl(word: String, syls: List<Syl>): List<String> {
        val out = ArrayList<String>()
        var i = 0
        for (s in syls) {
            if (i >= word.length) { out.add(""); continue }
            var w = word[i].toString(); i++
            if (s.base.length > 2 && s.base.endsWith("r") && i < word.length && word[i] == '儿') { w += "儿"; i++ }
            out.add(w)
        }
        return out
    }

    fun toneName(t: Int) = when (t) { 1 -> "1º"; 2 -> "2º"; 3 -> "3º"; 4 -> "4º"; else -> "neutro" }
    fun toneSymbol(t: Int) = when (t) { 1 -> "ˉ"; 2 -> "ˊ"; 3 -> "ˇ"; 4 -> "ˋ"; else -> "·" }
}
