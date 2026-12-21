package app.tonetrainer.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import java.io.File

/**
 * The user's "proven native pronunciation" database, generated on the device from an
 * Anki Local Audio Server `android.db` (tables `entries` and `android`).
 *
 * A recording is kept only when it is unambiguous:
 *  - its word is a *simplified* CC-CEDICT headword (not a traditional-only form),
 *  - that word has exactly one reading in CC-CEDICT,
 *  - CC-CEDICT does not note a different Taiwan pronunciation.
 * The recording is then indexed by its pinyin, so every word with an identical
 * pronunciation (homophone) can use it.
 */
class NativeAudioDb(private val context: Context) {
    val file: File get() = File(context.filesDir, "native_audio.db")
    private var cached: SQLiteDatabase? = null

    val exists get() = file.exists()

    fun db(): SQLiteDatabase? {
        if (!exists) return null
        return cached ?: SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).also { cached = it }
    }

    fun close() { cached?.close(); cached = null }

    data class ClipRef(val id: Long, val word: String, val pinyin: String, val speaker: String)

    fun index(): List<ClipRef> = db()?.rawQuery("SELECT id, word, pinyin, speaker FROM clips", null)?.use { c ->
        buildList { while (c.moveToNext()) add(ClipRef(c.getLong(0), c.getString(1), c.getString(2), c.getString(3))) }
    } ?: emptyList()

    fun blob(id: Long): ByteArray? = db()?.rawQuery("SELECT data FROM clips WHERE id=?", arrayOf("$id"))?.use { c ->
        if (c.moveToFirst()) c.getBlob(0) else null
    }

    fun speakers(): List<Speaker> = db()?.rawQuery(
        "SELECT name, clips, entries, trad_ratio, flagged FROM speakers ORDER BY clips DESC", null
    )?.use { c ->
        buildList {
            while (c.moveToNext()) {
                val ratio = c.getDouble(3)
                add(
                    Speaker(
                        name = c.getString(0), kind = "imported", items = c.getInt(1), tradRatio = ratio,
                        flagged = c.getInt(4) != 0, license = "arquivo pessoal",
                        note = "${c.getInt(1)} de ${c.getInt(2)} gravações aprovadas" +
                            if (c.getInt(4) != 0) " — ${(ratio * 100).toInt()}% em caracteres tradicionais (provável Taiwan/HK)" else "",
                    )
                )
            }
        }
    } ?: emptyList()

    fun delete() { close(); file.delete(); File(file.path + "-journal").delete() }

    data class Progress(val stage: String, val fraction: Float)
    data class Result(val entries: Int, val accepted: Int, val speakers: Int, val flaggedSpeakers: Int, val rejected: Map<String, Int>)

    /**
     * Imports [uri]. The file is first copied into internal storage (SQLite needs a real
     * file), filtered into native_audio.db, and the copy is deleted at the end.
     */
    fun import(uri: Uri, content: ContentDb, onProgress: (Progress) -> Unit): Result {
        val resolver = context.contentResolver
        val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
        } ?: -1L
        val workDir = File(context.filesDir, "import").apply { mkdirs() }
        val copy = File(workDir, "android.db")
        val free = StatFs(context.filesDir.path).availableBytes
        if (size > 0 && free < size + size / 5) {
            throw IllegalStateException("Espaço insuficiente: são necessários ~${(size * 1.2 / 1e6).toInt()} MB livres.")
        }
        try {
            onProgress(Progress("Copiando arquivo…", 0f))
            resolver.openInputStream(uri)!!.use { input ->
                copy.outputStream().use { out ->
                    val buf = ByteArray(1 shl 20)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        if (size > 0) onProgress(Progress("Copiando arquivo…", 0.4f * done / size))
                    }
                }
            }
            return filter(copy, content, onProgress)
        } finally {
            // the source database is large (~750 MB): never keep it around
            copy.delete()
            File(copy.path + "-journal").delete()
            File(copy.path + "-wal").delete()
            File(copy.path + "-shm").delete()
        }
    }

    internal fun filter(src: File, content: ContentDb, onProgress: (Progress) -> Unit): Result {
        val input = SQLiteDatabase.openDatabase(src.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
        input.use { inDb ->
            val tables = inDb.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(0)) }
            }
            require("entries" in tables && "android" in tables) {
                "Arquivo não reconhecido: esperava as tabelas 'entries' e 'android' (Local Audio Server). Encontrei: $tables"
            }

            onProgress(Progress("Carregando dicionário…", 0.42f))
            // simplified headword -> distinct readings; flags
            val readings = HashMap<String, MutableSet<String>>(150_000)
            val taiwan = HashSet<String>()
            val tradOnly = HashSet<String>()
            content.db.rawQuery("SELECT simp, trad, pinyin, taiwan, proper FROM words", null).use { c ->
                while (c.moveToNext()) {
                    val simp = c.getString(0)
                    if (c.getInt(4) == 0) readings.getOrPut(simp) { HashSet(2) }.add(c.getString(2))
                    else readings.getOrPut(simp) { HashSet(2) }
                    if (c.getInt(3) != 0) taiwan.add(simp)
                    val trad = c.getString(1)
                    if (trad != simp) tradOnly.add(trad)
                }
            }
            tradOnly.removeAll(readings.keys)
            // a form that is both a simplified headword and the traditional form of another word is ambiguous
            val ambiguousScript = HashSet<String>()
            content.db.rawQuery("SELECT DISTINCT trad FROM words WHERE trad<>simp", null).use { c ->
                while (c.moveToNext()) { val t = c.getString(0); if (t in readings) ambiguousScript.add(t) }
            }

            data class Cand(val word: String, val pinyin: String, val speaker: String, val file: String, val source: String)
            val cands = ArrayList<Cand>()
            val perSpeaker = HashMap<String, IntArray>() // [entries, tradEntries]
            val rejected = HashMap<String, Int>()
            fun reject(why: String) { rejected[why] = (rejected[why] ?: 0) + 1 }

            val total = inDb.rawQuery("SELECT COUNT(*) FROM entries", null).use { c -> c.moveToFirst(); c.getInt(0) }
            var seen = 0
            val seenKeys = HashSet<String>()
            inDb.rawQuery("SELECT expression, speaker, file, source FROM entries", null).use { c ->
                while (c.moveToNext()) {
                    seen++
                    if (seen % 5000 == 0) onProgress(Progress("Filtrando pronúncias ($seen/$total)…", 0.42f + 0.18f * seen / total.coerceAtLeast(1)))
                    val expr = c.getString(0)?.trim()?.substringBefore('(')?.trim() ?: continue
                    val speaker = c.getString(1)?.takeIf { it.isNotBlank() } ?: "desconhecido"
                    val st = perSpeaker.getOrPut(speaker) { IntArray(2) }
                    st[0]++
                    if (expr in tradOnly) { st[1]++; reject("forma tradicional"); continue }
                    val r = readings[expr]
                    if (r == null) { reject("fora do CC-CEDICT"); continue }
                    if (expr in ambiguousScript) { reject("grafia ambígua (simp./trad.)"); continue }
                    if (r.size != 1) { reject("mais de uma pronúncia"); continue }
                    if (expr in taiwan) { reject("pronúncia de Taiwan divergente"); continue }
                    val file = c.getString(2) ?: continue
                    val source = c.getString(3) ?: ""
                    if (!seenKeys.add("$source|$file")) continue
                    cands.add(Cand(expr, r.first(), speaker, file, source))
                }
            }

            onProgress(Progress("Gerando base de pronúncias nativas…", 0.6f))
            val tmp = File(file.path + ".tmp").apply { delete() }
            val out = SQLiteDatabase.openOrCreateDatabase(tmp, null)
            var result: Result? = null
            out.use { o ->
                o.execSQL("CREATE TABLE clips(id INTEGER PRIMARY KEY, word TEXT NOT NULL, pinyin TEXT NOT NULL, speaker TEXT NOT NULL, source TEXT NOT NULL, data BLOB NOT NULL)")
                o.execSQL("CREATE TABLE speakers(name TEXT PRIMARY KEY, entries INTEGER, clips INTEGER, trad_ratio REAL, flagged INTEGER)")
                val clipsPerSpeaker = HashMap<String, Int>()
                o.beginTransaction()
                try {
                    var n = 0
                    val v = ContentValues()
                    for (cd in cands) {
                        val data = inDb.rawQuery("SELECT data FROM android WHERE file=? AND source=? LIMIT 1", arrayOf(cd.file, cd.source)).use { c ->
                            if (c.moveToFirst()) c.getBlob(0) else null
                        } ?: continue
                        v.clear()
                        v.put("word", cd.word); v.put("pinyin", cd.pinyin); v.put("speaker", cd.speaker)
                        v.put("source", cd.source); v.put("data", data)
                        o.insert("clips", null, v)
                        clipsPerSpeaker[cd.speaker] = (clipsPerSpeaker[cd.speaker] ?: 0) + 1
                        n++
                        if (n % 500 == 0) {
                            o.setTransactionSuccessful(); o.endTransaction(); o.beginTransaction()
                            onProgress(Progress("Extraindo áudios ($n/${cands.size})…", 0.6f + 0.38f * n / cands.size))
                        }
                    }
                    var flaggedCount = 0
                    for ((name, st) in perSpeaker) {
                        val clips = clipsPerSpeaker[name] ?: 0
                        if (clips == 0) continue
                        val ratio = st[1].toDouble() / st[0].coerceAtLeast(1)
                        // speakers who mostly record traditional-script words are likely from Taiwan/HK
                        val flagged = st[0] >= 10 && ratio >= 0.3
                        if (flagged) flaggedCount++
                        o.execSQL("INSERT INTO speakers VALUES (?,?,?,?,?)", arrayOf(name, st[0], clips, ratio, if (flagged) 1 else 0))
                    }
                    o.execSQL("CREATE INDEX clips_py ON clips(pinyin)")
                    o.setTransactionSuccessful()
                    o.endTransaction()
                    result = Result(total, clipsPerSpeaker.values.sum(), clipsPerSpeaker.size, flaggedCount, rejected)
                } catch (e: Throwable) {
                    if (o.inTransaction()) o.endTransaction()
                    o.close()
                    tmp.delete()
                    throw e
                }
            }
            // swap in the new database only after it is closed
            close()
            file.delete()
            File(file.path + "-journal").delete()
            if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
            File(tmp.path + "-journal").delete()
            onProgress(Progress("Concluído", 1f))
            return result!!
        }
    }
}
