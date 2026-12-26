package app.tonetrainer

import app.tonetrainer.data.DefinitionText
import app.tonetrainer.data.shortDefs
import org.junit.Assert.assertEquals
import org.junit.Test

class DefinitionTextTest {

    @Test fun referenceGetsToneMarksInBrackets() {
        assertEquals(
            "Wei state, founded by Cao Cao 曹操 (Cáo Cāo), one of the Three Kingdoms",
            DefinitionText.format("Wei state, founded by Cao Cao 曹操[Cao2 Cao1], one of the Three Kingdoms")
        )
    }

    @Test fun traditionalSimplifiedPairKeepsSimplified() {
        assertEquals("afternoon; CL:个 (gè)", shortDefs("afternoon/CL:個|个[ge4]"))
        assertEquals("also written 三保太监", DefinitionText.format("also written 三保太監|三保太监"))
    }

    @Test fun umlautNeutralToneAndWordsWithLatinLetters() {
        assertEquals("see 鲁迅 (Lǔ Xùn)", DefinitionText.format("see 魯迅|鲁迅[Lu3 Xun4]"))
        assertEquals("女 (nǚ)", DefinitionText.format("女[nu:3]"))
        assertEquals("我的 (wǒ de)", DefinitionText.format("我的[wo3 de5]"))
        assertEquals("T恤 (T xù)", DefinitionText.format("T恤[T xu4]"))
        assertEquals("95后 (jiǔ wǔ hòu)", DefinitionText.format("95後|95后[jiu3 wu3 hou4]"))
        assertEquals("欧阳 (Ōu yáng)", DefinitionText.format("歐陽|欧阳[Ou1 yang2]"))
    }

    @Test fun rareCharactersAndPinyinAlone() {
        assertEquals("used in 鸡𭎂 (jī zōng)", DefinitionText.format("used in 鸡𭎂[ji1 zong1]"))
        assertEquals("used in 𪢌哰 (lán láo)", DefinitionText.format("used in 㘓哰|𪢌哰[lan2 lao2]"))
        assertEquals("cobalt (Taiwan pr. [gū])", DefinitionText.format("cobalt (Taiwan pr. [gu1])"))
    }

    @Test fun otherBracketsAndPlainTextAreKept() {
        assertEquals("Taiwanese [ue-á-tshài]", DefinitionText.format("Taiwanese [ue-á-tshài]"))
        assertEquals("to study; to learn", DefinitionText.format("to study; to learn"))
    }
}
