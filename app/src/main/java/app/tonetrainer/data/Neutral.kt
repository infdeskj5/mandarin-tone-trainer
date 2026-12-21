package app.tonetrainer.data

/**
 * Neutral tone (轻声) classification.
 *
 * Some neutral syllables are obligatory in standard Mandarin: grammatical particles and
 * suffixes (的 了 吗 子 们 么…), reduplicated syllables (妈妈, 看看) and words where the neutral
 * tone changes the meaning (东西 dōngxi "thing" × dōngxī "east and west").
 *
 * In other words the neutral tone is commonly optional: careful speech, dictionary
 * recordings, southern and Taiwan speakers often keep the citation tone (书记 shūji/shūjì,
 * 上边 shàngbian/shàngbiān, 事情 shìqing/shìqíng). For those syllables the citation tone of
 * the character is accepted as well.
 */
class Neutral(private val content: ContentDb) {
    private val cache = HashMap<String, List<Set<Int>>>()

    /** For every syllable, the extra tones accepted because its neutral tone is optional. */
    @Synchronized
    fun optionalTones(simp: String, syls: List<Syl>): List<Set<Int>> {
        if (syls.none { it.tone == 5 }) return syls.map { emptySet() }
        val key = simp + "|" + Pinyin.toNumbered(syls)
        cache[key]?.let { return it }
        val chars = Pinyin.charsPerSyl(simp, syls)
        val others = content.wordsBySimp(simp).map { it.syls }.filter { it != syls && it.size == syls.size }
        val out = syls.mapIndexed { i, s ->
            if (!isOptional(chars, syls, i, others)) emptySet()
            else content.wordsBySimp(chars[i].take(1))
                .mapNotNull { w -> w.syls.singleOrNull()?.takeIf { it.base == s.base && it.tone in 1..4 }?.tone }
                .toSet()
        }
        cache[key] = out
        return out
    }

    /** True when syllable [i] is neutral and the neutral tone is obligatory (see class doc). */
    fun isObligatory(simp: String, syls: List<Syl>, i: Int): Boolean {
        if (syls.getOrNull(i)?.tone != 5) return false
        val chars = Pinyin.charsPerSyl(simp, syls)
        val others = content.wordsBySimp(simp).map { it.syls }.filter { it != syls && it.size == syls.size }
        return !isOptional(chars, syls, i, others)
    }

    private fun isOptional(chars: List<String>, syls: List<Syl>, i: Int, others: List<List<Syl>>): Boolean {
        val s = syls[i]
        if (s.tone != 5 || i == 0) return false
        val c = chars[i]
        if (c in GRAMMATICAL) return false
        if (c == chars[i - 1]) return false // reduplication: 妈妈, 看看, 谢谢
        // another reading of the same word differs only here: the neutral tone is distinctive
        if (others.any { o -> o.indices.all { k -> o[k].base == syls[k].base && (k == i || o[k].tone == syls[k].tone) } }) return false
        return true
    }

    companion object {
        /** Particles and suffixes that are always toneless. */
        val GRAMMATICAL = setOf(
            "的", "了", "吗", "呢", "吧", "啊", "呀", "哪", "啦", "嘛", "哇", "呗", "喽", "么", "们",
            "着", "子", "头", "得", "地",
        )
    }
}
