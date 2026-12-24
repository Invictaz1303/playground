package com.toytao.dice.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GamePresets
import com.toytao.dice.ui.games.GameInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The app in both of its languages: Thai by default, English on request. */
class LocaleTest : MainActivityTestBase() {

    private val thai = Regex("[\\u0E00-\\u0E7F]")

    /** Everything a user can read or have read out on the current screen. */
    private fun visibleStrings(): List<String> {
        val all = ArrayList<String>()
        fun collect(node: SemanticsNode) {
            node.config.getOrNull(SemanticsProperties.Text)?.forEach { all.add(it.text) }
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.let(all::addAll)
            node.config.getOrNull(SemanticsProperties.StateDescription)?.let(all::add)
            node.children.forEach(::collect)
        }
        compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach(::collect)
        return all
    }

    /** Walks through every screen with content on it and returns all strings that were shown. */
    private fun tourTheApp(presetName: String): List<String> {
        val seen = ArrayList<String>()
        seen += visibleStrings()

        // A free roll with a locked die, a dropped die, a coin and a fudge die.
        typeNotation("3d6kh2+1d20+1dC+1dF-2")
        roll()
        trayDie(3).performClick()
        seen += visibleStrings()
        typeNotation("2d6+")
        seen += visibleStrings()
        typeNotation("2d6")

        compose.onNodeWithContentDescription(str(R.string.roll_custom_die)).performScrollTo().performClick()
        seen += visibleStrings()
        dialogButton(R.string.action_cancel).performClick()
        compose.onNodeWithContentDescription(str(R.string.action_save_preset)).performScrollTo().performClick()
        seen += visibleStrings()
        dialogField().performTextInput(presetName)
        dialogButton(R.string.action_save).performClick()
        waitForText(str(R.string.message_preset_saved))
        seen += visibleStrings()

        // Every game, with its verdict.
        for (game in GamePresets.all) {
            openTab(R.string.tab_games)
            scrollListTo(hasText(str(GameInfo.titleRes(game.rule))))
            seen += visibleStrings()
            compose.onNode(hasClickAction() and hasText(str(GameInfo.titleRes(game.rule)))).performClick()
            roll()
            seen += visibleStrings()
        }

        openTab(R.string.tab_games)
        scrollListTo(hasText(presetName))
        seen += visibleStrings()
        compose.onNodeWithContentDescription(str(R.string.cd_delete_preset, presetName)).performClick()
        seen += visibleStrings()
        dialogButton(R.string.action_cancel).performClick()

        openTab(R.string.tab_history)
        waitFor("the statistics") { exists(hasText(str(R.string.stats_luck))) }
        seen += visibleStrings()
        compose.onNodeWithContentDescription(str(R.string.action_clear_history)).performClick()
        seen += visibleStrings()
        dialogButton(R.string.action_cancel).performClick()

        openTab(R.string.tab_settings)
        seen += visibleStrings()
        return seen.filter { it != presetName }.distinct()
    }

    @Test
    fun thaiIsTheDefaultLanguage() {
        screenTitle("ทอยเต๋า").assertExists()
        tab(R.string.tab_roll).assertIsSelected()
        assertEquals("ทอย", str(R.string.tab_roll))
        val strings = tourTheApp("ชุดทดสอบ")
        // Plain numbers, notation and die names such as "D20" are the same in every language;
        // everything that has words in it must be Thai.
        val wordy = strings.filter { text -> text.any(Char::isLetter) && !notationLike(text) }
        val notThai = wordy.filter { !thai.containsMatchIn(it) }
        assertTrue("Not translated to Thai: $notThai", notThai.isEmpty())
        assertTrue("the tour saw ${wordy.size} texts", wordy.size > 60)
    }

    @Test
    @Config(qualifiers = "+en")
    fun englishHasNoThaiLeftOver() {
        screenTitle("Dice Roller").assertExists()
        compose.onNodeWithText("No dice selected").assertExists()
        assertEquals("Roll", str(R.string.tab_roll))
        val strings = tourTheApp("Test set")
        val leftOver = strings.filter { thai.containsMatchIn(it) }
        assertTrue("Thai text in the English app: $leftOver", leftOver.isEmpty())
        assertTrue(strings.count { text -> text.any(Char::isLetter) } > 60)
    }

    /** Dice notation and die names: "2d6+1d20-3", "D20", "3d6kh2", "dF", "d%". */
    private fun notationLike(text: String): Boolean =
        Regex("[0-9dDkhlCF%+\\-\\u2212\\u200B .,·:/=()H T]+").matches(text) || text == "2d6+"

    @Test
    fun bothLanguagesHaveTheSameDiceOnTheTable() {
        addDie(DieType.Coin)
        roll()
        val coin = shownDice().single()
        assertEquals("เหรียญ", coin.name)
        assertTrue(coin.face == "หัว" || coin.face == "ก้อย")
    }
}
