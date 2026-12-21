package app.tonetrainer.practice

import app.tonetrainer.App
import app.tonetrainer.data.Sandhi
import app.tonetrainer.data.Syl

/** Accepted tones per syllable: citation tone, tone sandhi and (if enabled) optional neutral tones. */
object Grading {
    fun word(simp: String, syls: List<Syl>): List<Set<Int>> {
        val sets = Sandhi.forWord(simp, syls)
        return withOptionalNeutral(simp, syls, sets)
    }

    fun withOptionalNeutral(simp: String, syls: List<Syl>, sets: List<Set<Int>>): List<Set<Int>> {
        val app = App.instance
        if (!app.prefs.optionalNeutral) return sets
        val opt = app.neutral.optionalTones(simp, syls)
        return sets.mapIndexed { i, s -> s + opt[i] }
    }

    /** Portuguese note shown after an answer when a neutral syllable also accepts its full tone. */
    fun neutralNote(simp: String, syls: List<Syl>): String? {
        val app = App.instance
        if (!app.prefs.optionalNeutral) return null
        val opt = app.neutral.optionalTones(simp, syls)
        val parts = syls.indices.filter { opt[it].isNotEmpty() }.map { i ->
            syls[i].marked + " ou " + opt[i].sorted().joinToString("/") { Syl(syls[i].base, it).marked }
        }
        return if (parts.isEmpty()) null else "Neutro opcional, ambos aceitos: " + parts.joinToString(", ")
    }
}
