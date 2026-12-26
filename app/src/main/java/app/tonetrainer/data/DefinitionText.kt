package app.tonetrainer.data

/**
 * Makes CC-CEDICT's cross-references readable: 曹操[Cao2 Cao1] becomes
 * 曹操 (Cáo Cāo), and 個|个[ge4] or a bare 個|个 keeps only the simplified form,
 * since the app shows simplified characters; pinyin alone in brackets also gets
 * tone marks. Only for display: the stored text stays as CC-CEDICT writes it,
 * because search reads it. Ported from hanziwriting's DefinitionText.
 */
object DefinitionText {

    // A word: Hanzi (with supplementary planes and 〇), plus the digits, Latin
    // letters and middle dots some words contain (95後, T恤, 卡爾·馬克思).
    private const val HAN = "[\\x{3400}-\\x{4DBF}\\x{4E00}-\\x{9FFF}\\x{F900}-\\x{FAFF}\\x{3007}\\x{20000}-\\x{323AF}]"
    private const val WORD = "(?:$HAN|[0-9A-Za-z·])+"
    private val REFERENCE = Regex("($WORD)(?:\\|($WORD))?\\[([^\\]\\[]*)]")
    private val BRACKETED_PINYIN = Regex("\\[([A-Za-z: ]+[1-5](?: [A-Za-z:]+[1-5])*)]")
    private val BARE_PAIR = Regex("($WORD)\\|($WORD)")
    private val HAN_CHAR = Regex(HAN)
    private val SYLLABLE = Regex("[A-Za-z]+(?::)?[A-Za-z]*[1-5]")

    fun format(definition: String): String {
        if ('[' !in definition && '|' !in definition) return definition
        val withPinyin = REFERENCE.replace(definition) { match ->
            val (first, second, pinyin) = match.destructured
            if (!HAN_CHAR.containsMatchIn(first)) return@replace match.value
            val word = simplified(first, second)
            val reading = toToneMarks(pinyin)
            if (reading.isEmpty()) word else "$word ($reading)"
        }
        // "Taiwan pr. [ling4]": pinyin alone keeps its brackets.
        val marked = BRACKETED_PINYIN.replace(withPinyin) { "[" + toToneMarks(it.groupValues[1]) + "]" }
        return BARE_PAIR.replace(marked) { match ->
            val (first, second) = match.destructured
            if (HAN_CHAR.containsMatchIn(first) && HAN_CHAR.containsMatchIn(second)) simplified(first, second)
            else match.value
        }
    }

    /** CC-CEDICT writes Traditional|Simplified, or one form when both are the same. */
    private fun simplified(first: String, second: String) = second.ifEmpty { first }

    /** "Cao2 Cao1" → "Cáo Cāo", "Lu:3 Xun4" → "Lǚ Xùn"; anything else is kept. */
    fun toToneMarks(cedictPinyin: String): String =
        cedictPinyin.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            .joinToString(" ") { token -> if (SYLLABLE.matches(token)) syllable(token) else token }
            .replace(" ,", ",")

    private fun syllable(token: String): String {
        val lower = token.lowercase().replace("u:", "v")
        val marked = Pinyin.mark(lower.dropLast(1), lower.last() - '0')
        return if (token.first().isUpperCase()) marked.replaceFirstChar { it.uppercaseChar() } else marked
    }
}
