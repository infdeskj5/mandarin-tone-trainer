package app.tonetrainer.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import java.io.File

data class Word(
    val simp: String,
    val trad: String,
    val pinyin: String,
    val defs: String,
    val hsk: Int,
    val nread: Int = 1,
    val taiwan: Boolean = false,
) {
    val syls get() = Pinyin.parse(pinyin)
    val key get() = "$simp|$pinyin"
    val shortDefs get() = shortDefs(defs)
}

/** The first three CC-CEDICT senses, with cross-references made readable. */
fun shortDefs(defs: String) = defs.split('/').take(3).joinToString("; ") { DefinitionText.format(it) }

data class Token(val word: String? = null, val pinyin: String? = null, val punct: String? = null, val name: Boolean = false)

data class Sentence(
    val id: Long,
    val text: String,
    val tokens: List<Token>,
    val nsyl: Int,
    val hsk: Int,
    val trPt: String?,
    val trEn: String?,
    val speaker: String,
    val audioId: Long,
    val license: String,
) {
    val translation get() = trPt ?: trEn ?: ""
    val audioUrl get() = "https://tatoeba.org/audio/download/$audioId"
}

data class Speaker(
    val name: String,
    val kind: String, // word | syllable | sentence | imported
    val items: Int,
    val tradRatio: Double,
    val flagged: Boolean,
    val license: String,
    val note: String,
)

/** Read-only content shipped in assets/content.db (built by tools/build_content.py). */
class ContentDb(private val context: Context, private val hskVersion: () -> Int = { 2 }) {
    /** Level and frequency columns for the selected HSK version (2.0 or 3.0). */
    private val H get() = if (hskVersion() == 3) "hsk3" else "hsk"
    private val F get() = if (hskVersion() == 3) "freq3" else "freq"

    val db: SQLiteDatabase by lazy { open() }

    private fun open(): SQLiteDatabase {
        val file = context.getDatabasePath("content.db")
        val prefs = context.getSharedPreferences("content", Context.MODE_PRIVATE)
        val stamp = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        if (!file.exists() || prefs.getLong("stamp", -1) != stamp) {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            context.assets.open("content.db").use { i -> tmp.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
            tmp.renameTo(file).also { if (!it) { file.delete(); tmp.renameTo(file) } }
            prefs.edit().putLong("stamp", stamp).apply()
        }
        return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
    }

    private fun wordFrom(c: android.database.Cursor) = Word(
        simp = c.getString(0), trad = c.getString(1), pinyin = c.getString(2), defs = c.getString(3),
        hsk = c.getInt(4), nread = c.getInt(5), taiwan = c.getInt(6) != 0,
    )

    private val WCOLS get() = "simp,trad,pinyin,defs,$H,nread,taiwan"

    fun hskWords(maxLevel: Int): List<Word> =
        db.rawQuery("SELECT $WCOLS FROM words WHERE $H BETWEEN 1 AND ? ORDER BY $H, $F", arrayOf("$maxLevel")).use { c ->
            buildList { while (c.moveToNext()) add(wordFrom(c)) }
        }

    fun wordsBySimp(simp: String): List<Word> =
        db.rawQuery("SELECT $WCOLS FROM words WHERE simp=? ORDER BY $H=0, proper", arrayOf(simp)).use { c ->
            buildList { while (c.moveToNext()) add(wordFrom(c)) }
        }

    fun word(simp: String, pinyin: String): Word? =
        db.rawQuery("SELECT $WCOLS FROM words WHERE simp=? AND pinyin=? LIMIT 1", arrayOf(simp, pinyin)).use { c ->
            if (c.moveToFirst()) wordFrom(c) else null
        }

    /** Best HSK level of a simplified word (0 = not in HSK 2.0). */
    fun hskOf(simp: String): Int =
        db.rawQuery("SELECT MAX($H) FROM words WHERE simp=? AND $H>0", arrayOf(simp)).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getInt(0) else 0
        }

    /** Words with the given exact numbered pinyin (homophones). */
    fun homophones(pinyin: String, limit: Int = 8): List<Word> =
        db.rawQuery("SELECT $WCOLS FROM words WHERE pinyin=? AND proper=0 ORDER BY $H=0, $H, $F LIMIT ?", arrayOf(pinyin, "$limit")).use { c ->
            buildList { while (c.moveToNext()) add(wordFrom(c)) }
        }

    /** Dictionary search by hanzi, pinyin (with or without tones) or English definition. */
    fun search(raw: String, limit: Int = 80): List<Word> {
        val q = raw.trim()
        if (q.isEmpty()) return emptyList()
        val out = LinkedHashMap<String, Word>()
        fun run(sql: String, vararg a: String) = db.rawQuery(sql, arrayOf(*a)).use { c ->
            while (c.moveToNext() && out.size < limit) { val w = wordFrom(c); out.putIfAbsent(w.key, w) }
        }
        val order = "ORDER BY ($H=0), $H, $F, length(simp)"
        if (q.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }) {
            run("SELECT $WCOLS FROM words WHERE simp=? OR trad=? $order", q, q)
            run("SELECT $WCOLS FROM words WHERE simp LIKE ? $order LIMIT $limit", "$q%")
            run("SELECT $WCOLS FROM words WHERE simp LIKE ? $order LIMIT $limit", "%$q%")
            return out.values.toList()
        }
        // pinyin: tokens like "ni3hao3", "nǐ hǎo", "nihao"
        val typed = splitTyped(q)
        if (typed != null) {
            val plain = typed.joinToString("") { it.base }
            val toned = typed.any { it.tone != 5 } || q.any { it in '1'..'5' }
            val candidates = ArrayList<Word>()
            db.rawQuery("SELECT $WCOLS FROM words WHERE plain=? $order LIMIT 300", arrayOf(plain)).use { c ->
                while (c.moveToNext()) candidates.add(wordFrom(c))
            }
            db.rawQuery("SELECT $WCOLS FROM words WHERE plain LIKE ? AND plain<>? $order LIMIT 200", arrayOf("$plain%", plain)).use { c ->
                while (c.moveToNext()) candidates.add(wordFrom(c))
            }
            for (w in candidates) {
                if (out.size >= limit) break
                if (toned) {
                    val ws = w.syls
                    if (ws.size < typed.size) continue
                    val ok = typed.indices.all { i -> typed[i].base == ws[i].base && (typed[i].tone == 5 && !q.contains('5') || typed[i].tone == ws[i].tone) }
                    if (!ok) continue
                }
                out.putIfAbsent(w.key, w)
            }
        }
        if (out.size < limit && q.length >= 2) {
            run("SELECT $WCOLS FROM words WHERE defs LIKE ? $order LIMIT $limit", "%$q%")
        }
        return out.values.toList()
    }

    /** Splits "nihao", "ni3hao3", "nǐ hǎo" into syllables using the syllable inventory. */
    fun splitTyped(q: String): List<Syl>? {
        val letters = StringBuilder()
        val markTone = HashMap<Int, Int>()   // letter index -> tone from a tone mark
        val digitAt = HashMap<Int, Int>()    // letters length -> explicit tone digit
        val cuts = HashSet<Int>()            // forced syllable boundaries
        for (ch in q.lowercase().replace("u:", "v")) {
            when {
                ch == ' ' || ch == '\'' || ch == '-' -> cuts.add(letters.length)
                ch in '1'..'5' -> { digitAt[letters.length] = ch - '0'; cuts.add(letters.length) }
                ch in 'a'..'z' -> letters.append(ch)
                else -> {
                    val s = Pinyin.parseTyped(ch.toString()) ?: return null
                    letters.append(s.base)
                    if (s.tone in 1..4) markTone[letters.length - 1] = s.tone
                }
            }
        }
        val str = letters.toString()
        val n = str.length
        if (n == 0) return null
        val best = arrayOfNulls<List<Syl>>(n + 1)
        best[0] = emptyList()
        for (a in 0 until n) {
            val prev = best[a] ?: continue
            for (b in minOf(n, a + 6) downTo a + 1) {
                val base = str.substring(a, b)
                if (base !in bases) continue
                if (cuts.any { it in (a + 1) until b }) continue
                val tone = digitAt[b] ?: (a until b).firstNotNullOfOrNull { markTone[it] } ?: 5
                val cand = prev + Syl(base, tone)
                if (best[b] == null || best[b]!!.size > cand.size) best[b] = cand
            }
        }
        return best[n]
    }

    /** All syllable bases known to Mandarin (from the syllable inventory + erhua forms). */
    val bases: Set<String> by lazy {
        val s = HashSet<String>()
        db.rawQuery("SELECT pinyin FROM syllables", null).use { c -> while (c.moveToNext()) s.add(c.getString(0).dropLast(1)) }
        s.addAll(listOf("m", "n", "ng", "hm", "hng", "er", "yo", "lo", "ei", "o"))
        s
    }

    /** numbered syllable ("zi4") -> asset path */
    val syllableAssets: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        db.rawQuery("SELECT pinyin, asset FROM syllables", null).use { c -> while (c.moveToNext()) m[c.getString(0)] = c.getString(1) }
        m
    }

    data class WordAudio(val simp: String, val pinyin: String, val speaker: String, val url: String)

    val wordAudio: List<WordAudio> by lazy {
        db.rawQuery("SELECT simp, pinyin, speaker, url FROM word_audio", null).use { c ->
            buildList { while (c.moveToNext()) add(WordAudio(c.getString(0), c.getString(1), c.getString(2), c.getString(3))) }
        }
    }

    fun speakers(): List<Speaker> =
        db.rawQuery("SELECT name, kind, items, trad_ratio, flagged, license, note FROM speakers ORDER BY kind, items DESC", null).use { c ->
            buildList {
                while (c.moveToNext()) add(Speaker(c.getString(0), c.getString(1), c.getInt(2), c.getDouble(3), c.getInt(4) != 0, c.getString(5), c.getString(6)))
            }
        }

    fun sentences(maxLevel: Int): List<Sentence> =
        db.rawQuery("SELECT id,text,tokens,nsyl,$H,tr_pt,tr_en,speaker,audio_id,license FROM sentences WHERE $H<=? ORDER BY $H DESC", arrayOf("$maxLevel")).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Sentence(
                        c.getLong(0), c.getString(1), parseTokens(c.getString(2)), c.getInt(3), c.getInt(4),
                        c.getString(5), c.getString(6), c.getString(7), c.getLong(8), c.getString(9),
                    )
                )
            }
        }

    fun sentenceCounts(): Map<Int, Int> =
        db.rawQuery("SELECT $H, COUNT(*) FROM sentences GROUP BY $H", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getInt(0), c.getInt(1)) }
        }

    private fun parseTokens(json: String): List<Token> {
        val a = JSONArray(json)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            if (o.has("w")) Token(word = o.getString("w"), pinyin = o.getString("p"), name = o.optInt("n") == 1)
            else Token(punct = o.getString("t"))
        }
    }
}
