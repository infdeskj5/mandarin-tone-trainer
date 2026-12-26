package app.tonetrainer.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Bumped on every change so Compose screens can observe settings. */
    var version by mutableIntStateOf(0)
        private set

    /** Bumped when the set of usable recordings changes (speakers, online access). */
    var audioVersion by mutableIntStateOf(0)
        private set

    private fun changed() { version++ }
    fun audioChanged() { audioVersion++; version++ }

    /** 2 = HSK 2.0 (levels 1–6), 3 = HSK 3.0 (levels 1–6 and the 7–9 band, stored as 7). */
    var hskVersion: Int
        get() = sp.getInt("hskver", 2)
        set(v) { sp.edit().putInt("hskver", if (v == 3) 3 else 2).apply(); changed() }

    val maxHskLevel: Int get() = if (hskVersion == 3) 7 else 6

    var hskLevel: Int
        get() = sp.getInt("hsk", 1).coerceIn(1, maxHskLevel)
        set(v) { sp.edit().putInt("hsk", v.coerceIn(1, maxHskLevel)).apply(); changed() }

    /** "HSK 4", "HSK 7–9" (3.0) or null when [level] is outside the selected HSK version. */
    fun hskName(level: Int): String? = when {
        level in 1..6 -> "HSK $level"
        level == 7 && hskVersion == 3 -> "HSK 7–9"
        else -> null
    }

    /** Short name of the level range in use, e.g. "HSK 2.0 · 1–3". */
    val hskRange: String get() = "HSK ${if (hskVersion == 3) "3.0" else "2.0"} · 1–" + if (hskLevel == 7) "7–9" else "$hskLevel"

    var sessionLength: Int
        get() = sp.getInt("session", 15)
        set(v) { sp.edit().putInt("session", v).apply(); changed() }

    var newCardsPerDay: Int
        get() = sp.getInt("newcards", 10)
        set(v) { sp.edit().putInt("newcards", v).apply(); changed() }

    var showTips: Boolean
        get() = sp.getBoolean("tips", true)
        set(v) { sp.edit().putBoolean("tips", v).apply(); changed() }

    var autoPlay: Boolean
        get() = sp.getBoolean("autoplay", true)
        set(v) { sp.edit().putBoolean("autoplay", v).apply(); changed() }

    /** 0 = adaptive, otherwise fixed number of syllables (3 = three or more). */
    var syllableMode: Int
        get() = sp.getInt("sylmode", 0)
        set(v) { sp.edit().putInt("sylmode", v).apply(); changed() }

    var showBaseInSrs: Boolean
        get() = sp.getBoolean("srsbase", true)
        set(v) { sp.edit().putBoolean("srsbase", v).apply(); changed() }

    var sentenceSpeed: Float
        get() = sp.getFloat("speed", 1f)
        set(v) { sp.edit().putFloat("speed", v).apply(); changed() }

    var allowOnline: Boolean
        get() = sp.getBoolean("online", true)
        set(v) { sp.edit().putBoolean("online", v).apply(); audioChanged() }

    var toneColors: Boolean
        get() = sp.getBoolean("tonecolors", true)
        set(v) { sp.edit().putBoolean("tonecolors", v).apply(); changed() }

    /** Accept the citation tone where the neutral tone is optional (书记 shūji / shūjì). */
    var optionalNeutral: Boolean
        get() = sp.getBoolean("optneutral", true)
        set(v) { sp.edit().putBoolean("optneutral", v).apply(); changed() }

    /** Strict neutral tone: only the neutral tone counts where a word has one. Off by default; the inverse of [optionalNeutral]. */
    var strictNeutral: Boolean
        get() = !optionalNeutral
        set(v) { optionalNeutral = !v }

    /** 0 = follow the system, 1 = light, 2 = dark. */
    var themeMode: Int
        get() = sp.getInt("theme", 0)
        set(v) { sp.edit().putInt("theme", v).apply(); changed() }

    fun speakerEnabled(s: Speaker): Boolean = sp.getBoolean("spk:${s.kind}:${s.name}", !s.flagged)
    /** Sets many speakers at once with a single write and a single index rebuild. */
    fun setSpeakersEnabled(list: List<Speaker>, on: (Speaker) -> Boolean) {
        val e = sp.edit()
        for (s in list) e.putBoolean("spk:${s.kind}:${s.name}", on(s))
        e.apply(); audioChanged()
    }

    fun setSpeakerEnabled(s: Speaker, on: Boolean) { sp.edit().putBoolean("spk:${s.kind}:${s.name}", on).apply(); audioChanged() }

    fun tipSeen(id: String) = sp.getBoolean("tip:$id", false)
    fun markTipSeen(id: String) { sp.edit().putBoolean("tip:$id", true).apply() }
}
