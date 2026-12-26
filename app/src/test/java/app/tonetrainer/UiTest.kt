package app.tonetrainer

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Opens each practice mode from the home screen without an imported database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class UiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun open(title: String) {
        rule.onNodeWithText(title).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Começar").performScrollTo().performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithText("Verificar").fetchSemanticsNodes().isNotEmpty() ||
            rule.onAllNodesWithText("Nenhuma", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    @Test fun wordTones() { open("Adivinhe os tons"); rule.onNodeWithText("Verificar").assertExists() }
    @Test fun syllableChoice() { open("Escolha a sílaba"); rule.onNodeWithText("Verificar").assertExists() }
    @Test fun typing() { open("Digite o pinyin"); rule.onNodeWithText("Verificar").assertExists() }

    @Test fun answerAndNext() {
        open("Adivinhe os tons")
        // answer every column with tone 1 and go on to the next word
        rule.onAllNodes(androidx.compose.ui.test.hasTestTag("tone-1")).fetchSemanticsNodes().indices.forEach {
            rule.onAllNodes(androidx.compose.ui.test.hasTestTag("tone-1"))[it].performScrollTo().performClick()
        }
        rule.onNodeWithText("Verificar").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Próxima").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Verificar").assertExists()
    }

    @Test fun voiceList() {
        open("Adivinhe os tons")
        rule.onNode(androidx.compose.ui.test.hasTestTag("voice-list")).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Vozes de", substring = true).assertExists()
        assert(rule.onAllNodes(androidx.compose.ui.test.hasTestTag("voice-row")).fetchSemanticsNodes().isNotEmpty())
        assert(rule.onAllNodesWithText("audio-cmn", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun minimalPairs() {
        rule.onNodeWithText("Sons parecidos").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Começar").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Todos").performClick()
        rule.waitForIdle()
        rule.waitUntil(15_000) { rule.onAllNodesWithText(" / ", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun sentence() {
        rule.onNodeWithText("Tons em frases").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Começar").performScrollTo().performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithText(" / ", substring = true).fetchSemanticsNodes().isNotEmpty() ||
            rule.onAllNodesWithText("Nenhuma", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    @Test @Config(qualifiers = "night") fun darkTheme() {
        rule.runOnUiThread { App.instance.prefs.themeMode = 2 }
        open("Escolha a sílaba")
        rule.onNodeWithText("Verificar").assertExists()
        rule.runOnUiThread { App.instance.prefs.themeMode = 0 }
    }

    @Test fun neutralTone() {
        rule.onNodeWithText("Tom neutro").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Começar").performScrollTo().performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithText("Qual pronúncia você ouviu?").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        // the two option buttons come after the question; pick the first one
        rule.onNode(androidx.compose.ui.test.hasTestTag("neutral-option-0")).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Próxima").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Qual pronúncia você ouviu?").assertExists()
    }

    @Test fun settingsHskVersion() {
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Configurações"))[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithText("HSK 3.0 (1–6 e 7–9)").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("HSK 7–9").performScrollTo().assertExists()
        rule.onNodeWithText("HSK 2.0 (6 níveis)").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("HSK 7–9").fetchSemanticsNodes().let { assert(it.isEmpty()) }
    }
}
