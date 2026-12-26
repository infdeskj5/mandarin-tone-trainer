package app.tonetrainer

import app.tonetrainer.audio.AudioRef
import app.tonetrainer.audio.VoiceCycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.random.Random

class VoiceCycleTest {
    private fun ref(speaker: String, word: String = "妈妈") = AudioRef.Remote("https://x/$speaker/$word", speaker, word)

    private val five = listOf("A", "B", "C", "D", "E").map { ref(it) }

    @Test fun everyVoiceBeforeAnyRepeats() {
        for (seed in 0 until 50) {
            val c = VoiceCycle(five, "妈妈", random = Random(seed))
            val heard = mutableListOf(c.current!!.speaker)
            repeat(4) { heard += c.next()!!.speaker }
            assertEquals(5, heard.toSet().size)
            // the second round again goes through all five
            val second = (1..5).map { c.next()!!.speaker }
            assertEquals(5, second.toSet().size)
        }
    }

    @Test fun pickingFromTheListCountsAsHeard() {
        val c = VoiceCycle(five, "妈妈", random = Random(1))
        val first = c.current!!
        val picked = c.voices.last().refs.first()
        c.choose(picked)
        val rest = (1..3).map { c.next()!!.speaker }
        assertEquals(setOf(first.speaker, picked.speaker) + rest, five.map { it.speaker }.toSet())
    }

    @Test fun previousSpeakerGoesLast() {
        for (seed in 0 until 20) {
            val c = VoiceCycle(five, "妈妈", avoidSpeaker = "C", random = Random(seed))
            assertNotEquals("C", c.current!!.speaker)
            assertEquals("C", c.voices.last().speaker)
        }
    }

    @Test fun ownRecordingFirstThenHomophones() {
        val refs = listOf(ref("Yue Tan", "马"), ref("Yue Tan", "妈"), ref("Fake estate", "妈"))
        val c = VoiceCycle(refs, "妈", random = Random(3))
        val yue = c.voices.first { it.speaker == "Yue Tan" }
        assertEquals("妈", VoiceCycle.recordedWord(yue.refs.first()))
        // two speakers, so a speaker's second recording only comes on the next round
        val heard = listOf(c.current!!) + (1..3).map { c.next()!! }
        assertEquals(refs.toSet(), heard.toSet())
    }

    @Test fun oneVoiceRotatesItsRecordings() {
        val refs = listOf(ref("Yue Tan", "马"), ref("Yue Tan", "妈"))
        val c = VoiceCycle(refs, "妈", random = Random(0))
        assertEquals("妈", VoiceCycle.recordedWord(c.current!!))
        assertEquals("马", VoiceCycle.recordedWord(c.next()!!))
        assertEquals("妈", VoiceCycle.recordedWord(c.next()!!))
    }
}
