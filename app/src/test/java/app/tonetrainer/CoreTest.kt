package app.tonetrainer

import app.tonetrainer.data.Pinyin
import app.tonetrainer.data.Sandhi
import app.tonetrainer.srs.Fsrs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    @Test fun toneMarks() {
        assertEquals("nǐ hǎo", Pinyin.marked("ni3 hao3"))
        assertEquals("liú", Pinyin.mark("liu", 2))
        assertEquals("guì", Pinyin.mark("gui", 4))
        assertEquals("lǜ", Pinyin.mark("lv", 4))
        assertEquals("dōu", Pinyin.mark("dou", 1))
        assertEquals("ma", Pinyin.mark("ma", 5))
        assertEquals("diǎnr", Pinyin.mark("dianr", 3))
    }

    @Test fun typed() {
        assertEquals("sheng1", Pinyin.parseTyped("shēng")!!.numbered)
        assertEquals("lv4", Pinyin.parseTyped("lü4")!!.numbered)
        assertEquals("ma5", Pinyin.parseTyped("ma")!!.numbered)
    }

    @Test fun thirdToneSandhi() {
        val acc = Sandhi.forWord("你好", Pinyin.parse("ni3 hao3"))
        assertEquals(setOf(2, 3), acc[0])
        assertEquals(setOf(3), acc[1])
        val three = Sandhi.forWord("展览馆", Pinyin.parse("zhan3 lan3 guan3"))
        assertEquals(setOf(2, 3), three[0]); assertEquals(setOf(2, 3), three[1]); assertEquals(setOf(3), three[2])
    }

    @Test fun buAndYi() {
        assertEquals(setOf(4, 2), Sandhi.forWord("不是", Pinyin.parse("bu4 shi4"))[0])
        assertEquals(setOf(4), Sandhi.forWord("不好", Pinyin.parse("bu4 hao3"))[0])
        assertEquals(setOf(1, 2), Sandhi.forWord("一样", Pinyin.parse("yi1 yang4"))[0])
        assertEquals(setOf(1, 4), Sandhi.forWord("一起", Pinyin.parse("yi1 qi3"))[0])
        assertEquals(setOf(1, 2), Sandhi.forWord("一个", Pinyin.parse("yi1 ge5"))[0])
    }

    @Test fun erhuaChars() {
        assertEquals(listOf("一", "点儿"), Pinyin.charsPerSyl("一点儿", Pinyin.parse("yi1 dianr3")))
    }

    @Test fun fsrsGrowsIntervals() {
        var st = Fsrs.State()
        var t = 0L
        st = Fsrs.review(st, Fsrs.GOOD, t)
        val first = st.due - t
        t = st.due
        st = Fsrs.review(st, Fsrs.GOOD, t)
        assertTrue(st.due - t > first)
        val lapse = Fsrs.review(st, Fsrs.AGAIN, st.due)
        assertTrue(lapse.stability < st.stability)
        assertEquals(1, lapse.lapses)
    }
}
