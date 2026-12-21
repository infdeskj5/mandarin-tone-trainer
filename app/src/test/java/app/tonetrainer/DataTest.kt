package app.tonetrainer

import android.content.ContentValues
import app.tonetrainer.audio.AudioRef
import app.tonetrainer.practice.PairCategory
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataTest {
    private val app get() = ApplicationProvider.getApplicationContext<App>()

    /** Builds a database with the same schema as Anki Local Audio Server's android.db. */
    private fun fakeAndroidDb(): File {
        val f = File(app.cacheDir, "android-test.db").apply { delete() }
        SQLiteDatabase.openOrCreateDatabase(f, null).use { db ->
            db.execSQL("CREATE TABLE entries (id integer PRIMARY KEY NOT NULL, expression text NOT NULL, reading text, source text NOT NULL, speaker text, display text, file text NOT NULL)")
            db.execSQL("CREATE TABLE android (id integer PRIMARY KEY NOT NULL, file text NOT NULL, source text NOT NULL, data blob NOT NULL)")
            db.execSQL("CREATE INDEX idx_android ON android(file, source)")
            val rows = listOf(
                "你好" to "ana", "实事" to "ana", "行" to "ana", "银行" to "ana", "东西" to "ana",
                "東西" to "tw", "臺灣" to "tw", "學生" to "tw", "銀行" to "tw", "電話" to "tw",
                "電腦" to "tw", "飛機" to "tw", "醫生" to "tw", "時間" to "tw", "問題" to "tw", "学生" to "tw",
                "xyzzy" to "ana",
            )
            for ((w, spk) in rows) {
                val file = "$spk/$w.mp3"
                db.insert("entries", null, ContentValues().apply { put("expression", w); put("source", "forvo"); put("speaker", spk); put("display", spk); put("file", file) })
                db.insert("android", null, ContentValues().apply { put("file", file); put("source", "forvo"); put("data", byteArrayOf(1, 2, 3)) })
            }
        }
        return f
    }

    @Test fun importKeepsOnlyProvenPronunciations() {
        val a = app
        val r = a.native.filter(fakeAndroidDb(), a.content) {}
        val idx = a.native.index()
        val words = idx.map { it.word }.toSet()
        assertTrue("你好" in words)
        assertTrue("实事" in words)
        assertTrue("银行" in words)       // yin2 hang2: one reading
        assertTrue("学生" in words)
        assertFalse("行" in words)         // xing2 / hang2
        assertFalse("东西" in words)       // dong1 xi1 / dong1 xi5
        assertFalse("東西" in words)       // traditional form
        assertFalse("xyzzy" in words)
        assertEquals("ni3 hao3", idx.first { it.word == "你好" }.pinyin)
        // speaker who records mostly traditional forms is flagged
        val tw = a.native.speakers().first { it.name == "tw" }
        assertTrue(tw.flagged)
        assertFalse(a.native.speakers().first { it.name == "ana" }.flagged)
        assertEquals(idx.size, r.accepted)
        // homophone propagation: 时事 has the same pinyin as 实事
        a.prefs.audioChanged() // done by ImportState after a real import
        val shishi = a.content.wordsBySimp("时事").first().pinyin
        assertTrue(a.audioIndex.forPinyin(shishi).any { it is AudioRef.Clip })
    }

    @Test fun dictionarySearch() {
        val c = app.content
        assertEquals("你好", c.search("你好").first().simp)
        assertTrue(c.search("ni3hao3").any { it.simp == "你好" })
        assertTrue(c.search("nǐhǎo").any { it.simp == "你好" })
        assertTrue(c.search("nihao").any { it.simp == "你好" })
        assertTrue(c.search("hello").any { it.simp == "你好" })
        assertTrue(c.hskWords(1).size >= 140)
        assertTrue(c.sentences(2).isNotEmpty())
        assertTrue(c.syllableAssets.containsKey("sheng1"))
    }

    @Test fun generatorProducesItems() {
        val g = app.generator
        assertTrue(g.wordItems(10).size == 10)
        assertTrue(g.pairItems(10, PairCategory.NASAL).all { p -> p.options.any { it.base == p.target.base } })
        assertTrue(g.contrasts("shen", PairCategory.ALL).containsAll(listOf("sheng", "sen")))
    }

    /** Audio-CMN keeps the HSK word recordings in 64k/hsk/ (a wrong path gave HTTP 404 in v0.1.1). */
    @Test fun wordAudioUrls() {
        val wa = app.content.wordAudio
        assertTrue(wa.size > 8000)
        assertTrue(wa.all { it.url.startsWith("https://raw.githubusercontent.com/hugolpz/audio-cmn/master/64k/hsk/cmn-") && it.url.endsWith(".mp3") })
    }
}
