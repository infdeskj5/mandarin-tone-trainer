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
import app.tonetrainer.data.Pinyin
import app.tonetrainer.practice.Grading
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
        val (yue, others) = wa.partition { it.speaker == "Yue Tan" }
        assertTrue(yue.size > 8000)
        assertTrue(yue.all { it.url.startsWith("https://raw.githubusercontent.com/hugolpz/audio-cmn/master/64k/hsk/cmn-") && it.url.endsWith(".mp3") })
        // Lingua Libre: MP3 transcodes on Wikimedia Commons, several speakers
        assertTrue(others.size > 2500)
        assertTrue(others.all { it.url.startsWith("https://upload.wikimedia.org/wikipedia/commons/transcoded/") && it.url.endsWith(".wav.mp3") })
        assertTrue(others.map { it.speaker }.distinct().size >= 5)
        // the audio index offers them, with the recorded word, for every word with an identical pronunciation
        val ll = others.first { it.speaker == "Fake estate" }
        val refs = app.audioIndex.forPinyin(ll.pinyin)
        assertTrue(refs.any { it is AudioRef.Remote && it.speaker == "Fake estate" && it.recordedWord != null })
    }

    @Test fun optionalNeutral() {
        val n = app.neutral
        fun opt(w: String, py: String) = n.optionalTones(w, Pinyin.parse(py))
        assertEquals(listOf(emptySet<Int>(), setOf(4)), opt("书记", "shu1 ji5"))
        assertEquals(listOf(emptySet<Int>(), setOf(2)), opt("事情", "shi4 qing5"))
        assertEquals(listOf(emptySet<Int>(), setOf(1)), opt("先生", "xian1 sheng5"))
        // obligatory: distinctive (东西), reduplication, suffix, particle
        assertEquals(listOf(emptySet<Int>(), emptySet<Int>()), opt("东西", "dong1 xi5"))
        assertEquals(listOf(emptySet<Int>(), emptySet<Int>()), opt("妈妈", "ma1 ma5"))
        assertEquals(listOf(emptySet<Int>(), emptySet<Int>()), opt("我们", "wo3 men5"))
        assertEquals(listOf(emptySet<Int>(), emptySet<Int>()), opt("椅子", "yi3 zi5"))
        // grading accepts both by default; "Aceitar só o tom neutro" (off by default) accepts only the neutral
        val syls = Pinyin.parse("shu1 ji5")
        assertEquals(false, app.prefs.strictNeutral)
        assertEquals(setOf(5, 4), Grading.word("书记", syls)[1])
        app.prefs.strictNeutral = true
        assertEquals(setOf(5), Grading.word("书记", syls)[1])
        assertEquals(null, Grading.neutralNote("书记", syls))
        app.prefs.strictNeutral = false
    }

    @Test fun neutralDrill() {
        app.prefs.hskLevel = 2
        val g = app.generator
        assertTrue(g.wordPool().none { it.syls.size == 1 && it.syls[0].tone == 5 })
        val items = g.neutralItems(12)
        assertEquals(12, items.size)
        assertEquals(6, items.count { it.hasNeutral })
        for (it in items) {
            assertEquals(2, it.options.size)
            assertEquals(it.item.syls, it.options[it.answer])
            val other = it.options[1 - it.answer]
            assertTrue(other != it.item.syls && other.map { s -> s.base } == it.item.syls.map { s -> s.base })
        }
        app.prefs.hskLevel = 1
    }

    @Test fun hskVersions() {
        val prefs = app.prefs
        prefs.hskVersion = 2; prefs.hskLevel = 1
        val v2 = app.content.hskWords(1).distinctBy { it.simp }.size
        assertEquals(6, prefs.maxHskLevel)
        prefs.hskVersion = 3
        assertEquals(7, prefs.maxHskLevel)
        val v3 = app.content.hskWords(1).distinctBy { it.simp }.size
        assertTrue("HSK 2.0 level 1: $v2, HSK 3.0 level 1: $v3", v2 in 140..160 && v3 in 480..700)
        assertEquals(1, app.content.hskOf("回答")) // HSK 2.0: level 2, HSK 3.0: level 1
        assertEquals("HSK 7–9", prefs.hskName(7))
        assertTrue(app.content.sentences(1).size > 300)
        assertTrue(app.generator.wordItems(10).size == 10)
        prefs.hskLevel = 7
        prefs.hskVersion = 2
        assertEquals(6, prefs.hskLevel) // clamped back into the HSK 2.0 range
        assertEquals(null, prefs.hskName(7))
        assertEquals(2, app.content.hskOf("回答"))
        prefs.hskLevel = 1
    }
}
