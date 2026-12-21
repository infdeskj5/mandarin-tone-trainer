package app.tonetrainer.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.tonetrainer.srs.Fsrs
import java.util.Calendar

data class Card(
    val id: Long,
    val simp: String,
    val pinyin: String,
    val defs: String,
    val hsk: Int,
    val state: Fsrs.State,
) {
    val syls get() = Pinyin.parse(pinyin)
}

data class Attempt(val mode: String, val expected: String, val answer: String, val correct: Boolean)

/** Progress, attempts (for adaptive practice and statistics) and spaced-repetition cards. */
class UserDb(context: Context) : SQLiteOpenHelper(context, "user.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE cards(id INTEGER PRIMARY KEY, simp TEXT NOT NULL, pinyin TEXT NOT NULL,
            defs TEXT NOT NULL, hsk INTEGER NOT NULL, added INTEGER NOT NULL, introduced INTEGER NOT NULL DEFAULT 0,
            due INTEGER NOT NULL, stability REAL NOT NULL DEFAULT 0, difficulty REAL NOT NULL DEFAULT 0,
            reps INTEGER NOT NULL DEFAULT 0, lapses INTEGER NOT NULL DEFAULT 0, last_review INTEGER NOT NULL DEFAULT 0,
            UNIQUE(simp, pinyin))"""
        )
        db.execSQL("CREATE TABLE reviews(id INTEGER PRIMARY KEY, card_id INTEGER NOT NULL, ts INTEGER NOT NULL, grade INTEGER NOT NULL)")
        db.execSQL(
            """CREATE TABLE attempts(id INTEGER PRIMARY KEY, ts INTEGER NOT NULL, mode TEXT NOT NULL,
            item TEXT NOT NULL, expected TEXT NOT NULL, answer TEXT NOT NULL, correct INTEGER NOT NULL, speaker TEXT)"""
        )
        db.execSQL("CREATE INDEX att_mode ON attempts(mode, ts)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    // ------------------------------------------------------------------ cards
    fun addCard(w: Word): Boolean {
        val v = ContentValues().apply {
            put("simp", w.simp); put("pinyin", w.pinyin); put("defs", w.defs); put("hsk", w.hsk)
            put("added", System.currentTimeMillis()); put("due", 0L)
        }
        return writableDatabase.insertWithOnConflict("cards", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun addCards(words: List<Word>): Int {
        var n = 0
        writableDatabase.beginTransaction()
        try { for (w in words) if (addCard(w)) n++; writableDatabase.setTransactionSuccessful() } finally { writableDatabase.endTransaction() }
        return n
    }

    fun removeCard(simp: String, pinyin: String) {
        writableDatabase.delete("cards", "simp=? AND pinyin=?", arrayOf(simp, pinyin))
    }

    fun cardKeys(): Set<String> = readableDatabase.rawQuery("SELECT simp, pinyin FROM cards", null).use { c ->
        buildSet { while (c.moveToNext()) add("${c.getString(0)}|${c.getString(1)}") }
    }

    private fun cardFrom(c: android.database.Cursor) = Card(
        c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4),
        Fsrs.State(c.getDouble(5), c.getDouble(6), c.getInt(7), c.getInt(8), c.getLong(9), c.getLong(10)),
    )

    private val CCOLS = "id, simp, pinyin, defs, hsk, stability, difficulty, reps, lapses, last_review, due"

    fun allCards(): List<Card> = readableDatabase.rawQuery("SELECT $CCOLS FROM cards ORDER BY due", null).use { c ->
        buildList { while (c.moveToNext()) add(cardFrom(c)) }
    }

    fun startOfDay(now: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
        timeInMillis = now; set(Calendar.HOUR_OF_DAY, 4); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (timeInMillis > now) add(Calendar.DAY_OF_MONTH, -1)
    }.timeInMillis

    fun newIntroducedToday(): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM cards WHERE introduced>=?", arrayOf("${startOfDay()}")
    ).use { c -> c.moveToFirst(); c.getInt(0) }

    /** Due reviews (oldest first) followed by up to [newLimit] new cards. */
    fun dueCards(newLimit: Int, now: Long = System.currentTimeMillis()): List<Card> {
        val due = readableDatabase.rawQuery("SELECT $CCOLS FROM cards WHERE reps>0 AND due<=? ORDER BY due", arrayOf("$now")).use { c ->
            buildList { while (c.moveToNext()) add(cardFrom(c)) }
        }
        val remaining = (newLimit - newIntroducedToday()).coerceAtLeast(0)
        val fresh = readableDatabase.rawQuery("SELECT $CCOLS FROM cards WHERE reps=0 ORDER BY hsk, added LIMIT ?", arrayOf("$remaining")).use { c ->
            buildList { while (c.moveToNext()) add(cardFrom(c)) }
        }
        return due + fresh
    }

    fun counts(): Triple<Int, Int, Int> { // due, new, total
        val now = System.currentTimeMillis()
        val db = readableDatabase
        fun q(sql: String, vararg a: String) = db.rawQuery(sql, arrayOf(*a)).use { c -> c.moveToFirst(); c.getInt(0) }
        return Triple(
            q("SELECT COUNT(*) FROM cards WHERE reps>0 AND due<=?", "$now"),
            q("SELECT COUNT(*) FROM cards WHERE reps=0"),
            q("SELECT COUNT(*) FROM cards"),
        )
    }

    fun saveReview(card: Card, grade: Int): Card {
        val now = System.currentTimeMillis()
        val ns = Fsrs.review(card.state, grade, now)
        val v = ContentValues().apply {
            put("stability", ns.stability); put("difficulty", ns.difficulty); put("reps", ns.reps)
            put("lapses", ns.lapses); put("last_review", ns.lastReview); put("due", ns.due)
        }
        if (card.state.isNew) v.put("introduced", now)
        writableDatabase.update("cards", v, "id=?", arrayOf("${card.id}"))
        writableDatabase.insert("reviews", null, ContentValues().apply { put("card_id", card.id); put("ts", now); put("grade", grade) })
        return card.copy(state = ns)
    }

    // --------------------------------------------------------------- attempts
    fun logAttempt(mode: String, item: String, expected: String, answer: String, correct: Boolean, speaker: String?) {
        writableDatabase.insert("attempts", null, ContentValues().apply {
            put("ts", System.currentTimeMillis()); put("mode", mode); put("item", item)
            put("expected", expected); put("answer", answer); put("correct", if (correct) 1 else 0); put("speaker", speaker)
        })
    }

    fun attempts(modes: List<String>? = null, limit: Int = 5000): List<Attempt> {
        val where = modes?.let { m -> "WHERE mode IN (${m.joinToString(",") { "'$it'" }})" } ?: ""
        return readableDatabase.rawQuery("SELECT mode, expected, answer, correct FROM attempts $where ORDER BY ts DESC LIMIT $limit", null).use { c ->
            buildList { while (c.moveToNext()) add(Attempt(c.getString(0), c.getString(1), c.getString(2), c.getInt(3) != 0)) }
        }
    }

    /** (attempts, correct) per mode, all time and today */
    fun modeSummary(): Map<String, IntArray> {
        val sod = startOfDay()
        return readableDatabase.rawQuery(
            "SELECT mode, COUNT(*), SUM(correct), SUM(ts>=?), SUM(CASE WHEN ts>=? THEN correct ELSE 0 END) FROM attempts GROUP BY mode",
            arrayOf("$sod", "$sod"),
        ).use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), intArrayOf(c.getInt(1), c.getInt(2), c.getInt(3), c.getInt(4))) } }
    }

    /** Consecutive days (ending today or yesterday) with at least one attempt or review. */
    fun streak(): Int {
        val days = readableDatabase.rawQuery(
            "SELECT DISTINCT date(ts/1000 - 14400, 'unixepoch', 'localtime') AS d FROM " +
                "(SELECT ts FROM attempts UNION ALL SELECT ts FROM reviews) ORDER BY d DESC LIMIT 400", null
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        if (days.isEmpty()) return 0
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val cal = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() - 14_400_000 }
        if (days.first() != fmt.format(cal.time)) {
            cal.add(Calendar.DAY_OF_MONTH, -1)
            if (days.first() != fmt.format(cal.time)) return 0
        }
        var n = 0
        for (d in days) {
            if (d == fmt.format(cal.time)) { n++; cal.add(Calendar.DAY_OF_MONTH, -1) } else break
        }
        return n
    }
}
