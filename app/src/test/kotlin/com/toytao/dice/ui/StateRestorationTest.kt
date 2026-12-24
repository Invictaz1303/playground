package com.toytao.dice.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

/** Rotation, activity recreation and a full restart must not lose what the user did. */
class StateRestorationTest : MainActivityTestBase() {

    private fun rotate(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        recreate()
    }

    @Test
    fun rotationKeepsThePoolTheDiceTheLocksAndTheTotal() {
        typeNotation("3d100+2d20+4")
        roll()
        trayDie(1).performClick()
        trayDie(3).performClick()
        val before = shownDice()
        val total = assertTotalMatchesDice(modifier = 4)

        rotate("+land")
        // Landscape uses the navigation rail; the same four destinations are there.
        for (label in listOf(R.string.tab_roll, R.string.tab_games, R.string.tab_history, R.string.tab_settings)) {
            tab(label).assertExists()
        }
        tab(R.string.tab_roll).assertIsSelected()
        assertEquals(before, shownDice())
        assertEquals(total, assertTotalMatchesDice(modifier = 4))
        poolNotation("3d100+2d20+4").assertExists()
        notationField().assertTextContains("3d100+2d20+4")
        // Nothing is rolling: the old roll is not replayed.
        assertFalse(exists(hasContentDescription(str(R.string.roll_in_progress))))

        // The locks still work after the rotation.
        compose.onNodeWithText(str(R.string.action_reroll_unlocked)).performClick()
        awaitResult()
        val after = shownDice()
        assertEquals(before[1], after[1])
        assertEquals(before[3], after[3])
        assertTotalMatchesDice(modifier = 4)

        rotate("+port")
        assertEquals(after, shownDice())
        assertTotalMatchesDice(modifier = 4)
    }

    @Test
    fun rotatingWhileTheDiceTumbleStillEndsWithAResult() {
        addDie(DieType.D6, times = 4)
        rollButton().performClick()
        compose.onNodeWithContentDescription(str(R.string.roll_in_progress)).assertExists()
        rotate("+land")
        // The view model decides when the roll is over. The tray starts its animation afresh
        // after the rotation, but must not keep tumbling (and ignoring taps) past that moment.
        waitFor("the roll to finish") { !exists(hasContentDescription(str(R.string.roll_in_progress))) }
        for (index in 0 until 4) trayDie(index).assertIsEnabled()
        awaitResult()
        assertEquals(4, shownDice().size)
        assertTotalMatchesDice()
        rollButton().assertExists()
        // Exactly one roll was recorded.
        openTab(R.string.tab_history)
        waitFor("one roll in the history") { exists(hasText("1") and hasText(str(R.string.stats_rolls))) }
    }

    @Test
    fun theSelectedTabAndOpenDialogsSurviveRecreation() {
        // The custom die dialog keeps what was typed.
        compose.onNodeWithContentDescription(str(R.string.roll_custom_die)).performScrollTo().performClick()
        dialogField().performTextInput("12")
        recreate()
        dialogField().assertTextContains("12")
        dialogButton(R.string.action_add).performClick()
        compose.waitForIdle()
        assertFalse(exists(isDialog()))
        poolNotation("1d12").assertExists()

        // A half-typed formula and its error stay in the field.
        typeNotation("1d12+")
        recreate()
        notationField().assertTextContains("1d12+")
        compose.onNodeWithText(str(R.string.notation_error_syntax)).assertExists()
        poolNotation("1d12").assertExists()

        roll()
        openTab(R.string.tab_history)
        compose.onNodeWithContentDescription(str(R.string.action_clear_history)).performClick()
        recreate()
        tab(R.string.tab_history).assertIsSelected()
        inDialog(hasText(str(R.string.dialog_clear_history_title))).assertExists()
        dialogButton(R.string.action_cancel).performClick()
        compose.waitForIdle()
        assertEquals(1, shownDice().size)

        openTab(R.string.tab_settings)
        recreate()
        tab(R.string.tab_settings).assertIsSelected()
        screenTitle(str(R.string.settings_title)).assertExists()
    }

    @Test
    fun aGameInProgressSurvivesRotation() {
        openTab(R.string.tab_games)
        compose.onNode(hasClickAction() and hasText(str(GameInfo.titleRes(GamePresets.POKER_DICE.rule)))).performClick()
        roll()
        trayDie(2).performClick()
        val before = shownDice()
        val verdict = bannerTexts()

        rotate("+land")
        assertEquals(before, shownDice())
        assertEquals(verdict, bannerTexts())
        rollButton().assertTextContains(str(R.string.action_roll_again, 2))
        roll()
        assertEquals(before[2], shownDice()[2])
        rollButton().assertTextContains(str(R.string.action_roll_again, 1))
    }

    @Test
    fun closingAndReopeningTheAppBringsBackDiceGameHistoryAndSets() {
        typeNotation("2d10+3")
        compose.onNodeWithContentDescription(str(R.string.action_save_preset)).performScrollTo().performClick()
        dialogField().performTextInput("สองลูกสิบหน้า")
        dialogButton(R.string.action_save).performClick()
        compose.waitForIdle()
        roll()
        roll()

        restartProcess()
        // The dice are back, the table is empty until the next roll. The stored session is read
        // on a background thread after the first frame, so it is waited for.
        waitFor("the stored dice to come back") { exists(hasText(shown("2d10+3"))) }
        poolNotation("2d10+3").assertExists()
        notationField().assertTextContains("2d10+3")
        assertTrue(shownDice().isEmpty())
        rollButton().assertExists()
        roll()
        assertTotalMatchesDice(modifier = 3)

        openTab(R.string.tab_history)
        waitFor("three rolls in the history") { exists(hasText("3") and hasText(str(R.string.stats_rolls))) }
        assertEquals(3, compose.onAllNodes(hasText(shown("2d10+3"))).fetchSemanticsNodes().size)
        openTab(R.string.tab_games)
        scrollListTo(hasText("สองลูกสิบหน้า"))
        compose.onNode(hasClickAction() and hasText("สองลูกสิบหน้า") and hasText(shown("2d10+3"))).assertExists()

        // A running game is resumed as that game.
        scrollListTo(hasText(str(GameInfo.titleRes(GamePresets.HI_LO.rule))))
        compose.onNode(hasClickAction() and hasText(str(GameInfo.titleRes(GamePresets.HI_LO.rule)))).performClick()
        compose.waitForIdle()
        restartProcess()
        waitFor("the stored game to come back") { exists(hasText(shown("3d6"))) }
        screenTitle(str(GameInfo.titleRes(GamePresets.HI_LO.rule))).assertExists()
        poolNotation("3d6").assertExists()
        roll()
        assertTrue(hasOutcomeBanner())
    }
}
