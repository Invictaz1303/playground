package com.toytao.dice.ui

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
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
import androidx.compose.ui.test.performTextReplacement
import com.toytao.dice.AppViewModel
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GamePreset
import com.toytao.dice.core.GamePresets
import com.toytao.dice.core.GameRule
import com.toytao.dice.core.PokerDice
import com.toytao.dice.ui.games.GameInfo
import com.toytao.dice.ui.games.OutcomeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The games tab: built-in games with their verdicts, and the user's saved dice sets. */
class GamesFlowTest : MainActivityTestBase() {

    private fun title(game: GamePreset) = str(GameInfo.titleRes(game.rule))

    private fun gameCard(game: GamePreset) = compose.onNode(hasClickAction() and hasText(title(game)))

    private fun selectGame(game: GamePreset) {
        openTab(R.string.tab_games)
        scrollListTo(hasText(title(game)))
        gameCard(game).performClick()
        compose.waitForIdle()
        // Picking a game leads straight to the table.
        tab(R.string.tab_roll).assertIsSelected()
    }

    private fun savePreset(name: String) {
        compose.onNodeWithContentDescription(str(R.string.action_save_preset)).performScrollTo().performClick()
        dialogField().performTextInput(name)
        dialogButton(R.string.action_save).performClick()
        compose.waitForIdle()
    }

    @Test
    fun aSavedDiceSetAppearsInGamesAndCanBeLoadedAndDeleted() {
        openTab(R.string.tab_games)
        scrollListTo(hasText(str(R.string.games_saved_empty)))
        compose.onNodeWithText(str(R.string.games_saved_empty)).assertExists()

        openTab(R.string.tab_roll)
        typeNotation("2d8+1d4+2")
        compose.onNodeWithContentDescription(str(R.string.action_save_preset)).performScrollTo().performClick()
        inDialog(hasText(str(R.string.dialog_save_preset_title))).assertExists()
        // The dialog says what is being saved, and refuses an empty name.
        inDialog(hasText(shown("2d8+1d4+2"))).assertExists()
        dialogButton(R.string.action_save).assertIsNotEnabled()
        dialogField().performTextReplacement("   ")
        dialogButton(R.string.action_save).assertIsNotEnabled()
        // Names are cut at the maximum length.
        dialogField().performTextReplacement("x".repeat(60))
        dialogField().assertTextContains("x".repeat(AppViewModel.MAX_PRESET_NAME_LENGTH))
        dialogField().performTextReplacement("  ดาบเพลิง  ")
        dialogButton(R.string.action_save).assertIsEnabled().performClick()
        compose.waitForIdle()
        assertFalse(exists(isDialog()))
        waitForText(str(R.string.message_preset_saved))

        savePreset("ชุดที่สอง")
        // The "saved" message is still on screen, and must not be in the way of the roll button.
        waitForText(str(R.string.message_preset_saved))
        typeNotation("1d6")
        roll()
        assertEquals(1, shownDice().size)

        openTab(R.string.tab_games)
        scrollListTo(hasText("ชุดที่สอง"))
        assertFalse(exists(hasText(str(R.string.games_saved_empty))))
        compose.onNode(hasClickAction() and hasText("ดาบเพลิง") and hasText(shown("2d8+1d4+2"))).assertExists()

        compose.onNode(hasClickAction() and hasText("ดาบเพลิง")).performClick()
        compose.waitForIdle()
        tab(R.string.tab_roll).assertIsSelected()
        poolNotation("2d8+1d4+2").assertExists()
        // Loading a set clears the table of the previous roll.
        assertTrue(shownDice().isEmpty())
        roll()
        assertEquals(listOf("D8", "D8", "D4"), shownDice().map { it.name })
        assertTotalMatchesDice(modifier = 2)

        // Delete asks first.
        openTab(R.string.tab_games)
        scrollListTo(hasText("ชุดที่สอง"))
        val delete = compose.onNodeWithContentDescription(str(R.string.cd_delete_preset, "ดาบเพลิง"))
        delete.performClick()
        inDialog(hasText(str(R.string.dialog_delete_preset_message, "ดาบเพลิง"))).assertExists()
        dialogButton(R.string.action_cancel).performClick()
        compose.waitForIdle()
        compose.onNode(hasClickAction() and hasText("ดาบเพลิง")).assertExists()
        delete.performClick()
        dialogButton(R.string.action_delete).performClick()
        compose.waitForIdle()
        assertFalse(exists(hasText("ดาบเพลิง")))
        compose.onNode(hasClickAction() and hasText("ชุดที่สอง")).assertExists()
        waitForText(str(R.string.message_preset_deleted))
    }

    @Test
    fun everyBuiltInGameLoadsItsDiceAndShowsAnOutcome() {
        for (game in GamePresets.all) {
            selectGame(game)
            // The header names the game and explains it.
            compose.onNodeWithText(title(game)).assertExists()
            compose.onNodeWithText(str(GameInfo.descriptionRes(game.rule))).assertExists()
            poolNotation(game.pool.toNotation()).assertExists()
            compose.onNodeWithContentDescription(str(R.string.action_exit_game)).assertExists()
            assertTrue("${game.id} starts with an empty table", shownDice().isEmpty())

            repeat(3) {
                roll()
                val dice = shownDice()
                assertEquals(game.id, game.pool.totalDice, dice.size)
                val banner = bannerTexts()
                assertTrue("${game.id} shows a verdict", banner.isNotEmpty() && banner.all { it.isNotBlank() })
                assertEquals(game.id, expectedHeadline(game, dice), banner.first())
            }

            // The card of the running game is marked on the games tab.
            openTab(R.string.tab_games)
            scrollListTo(hasText(title(game)))
            gameCard(game).assertIsSelected()
            openTab(R.string.tab_roll)
        }
    }

    /** The headline the rules call for, worked out from the dice the screen shows. */
    private fun expectedHeadline(game: GamePreset, dice: List<ShownDie>): String {
        val faces = dice.map { faceValue(it.face) }
        val kept = dice.filter { !it.dropped }.map { faceValue(it.face) }
        return when (game.rule) {
            GameRule.HI_LO -> when {
                faces.distinct().size == 1 -> str(R.string.outcome_hilo_triple, faces[0])
                faces.sum() <= 10 -> str(R.string.outcome_hilo_low, faces.sum())
                faces.sum() == 11 -> str(R.string.outcome_hilo_eleven, 11)
                else -> str(R.string.outcome_hilo_high, faces.sum())
            }
            GameRule.TWO_DICE ->
                if (faces[0] == faces[1]) str(R.string.outcome_double, faces[0]) else str(R.string.outcome_sum, faces.sum())
            GameRule.D20_CHECK, GameRule.D20_ADVANTAGE, GameRule.D20_DISADVANTAGE -> when (kept.single()) {
                20 -> str(R.string.outcome_d20_critical)
                1 -> str(R.string.outcome_d20_fumble)
                else -> str(R.string.outcome_d20_natural, kept.single())
            }
            GameRule.POKER_DICE -> str(OutcomeFormatter.pokerHandRes(PokerDice.classify(faces)))
            GameRule.COIN_FLIP -> str(if (faces[0] == 1) R.string.outcome_coin_heads else R.string.outcome_coin_tails)
            GameRule.PERCENTILE -> str(R.string.outcome_percentile, faces[0])
            GameRule.FUDGE -> when {
                faces.sum() > 0 -> str(R.string.outcome_fudge_positive, faces.sum())
                faces.sum() < 0 -> str(R.string.outcome_fudge_negative, -faces.sum())
                else -> str(R.string.outcome_fudge_zero)
            }
        }
    }

    @Test
    fun advantageKeepsTheHigherAndDisadvantageTheLowerD20() {
        selectGame(GamePresets.D20_ADVANTAGE)
        repeat(5) {
            roll()
            val dice = shownDice()
            val values = dice.map { it.face.toInt() }
            if (values[0] != values[1]) {
                assertEquals(values.min(), dice.single { it.dropped }.face.toInt())
            }
            assertEquals(values.max(), assertTotalMatchesDice())
            assertTrue(bannerTexts().last().contains(str(R.string.outcome_d20_advantage)))
        }
        selectGame(GamePresets.D20_DISADVANTAGE)
        repeat(5) {
            roll()
            val values = shownDice().map { it.face.toInt() }
            assertEquals(values.min(), assertTotalMatchesDice())
            assertTrue(bannerTexts().last().contains(str(R.string.outcome_d20_disadvantage)))
        }
    }

    @Test
    fun aModifierKeepsTheGameButOtherDiceLeaveIt() {
        selectGame(GamePresets.D20_CHECK)
        val plus = compose.onNodeWithContentDescription(str(R.string.cd_modifier_increase))
        plus.performScrollTo()
        repeat(5) { plus.performClick() }
        compose.onNodeWithText(title(GamePresets.D20_CHECK)).assertExists()
        roll()
        val natural = shownDice().single().face.toInt()
        assertTotalMatchesDice(modifier = 5)
        // The verdict gives the total with the modifier.
        assertTrue(bannerTexts().last().contains(str(R.string.outcome_d20_total, natural + 5)))

        // A second d20 is no longer a D20 check: back to free play, without a verdict.
        addDie(DieType.D20)
        assertFalse(exists(hasContentDescription(str(R.string.action_exit_game))))
        screenTitle(str(R.string.roll_title)).assertExists()
        roll()
        assertFalse(hasOutcomeBanner())
        openTab(R.string.tab_games)
        gameCard(GamePresets.D20_CHECK).assertIsNotSelected()
    }

    @Test
    fun leavingAGameKeepsItsDice() {
        selectGame(GamePresets.HI_LO)
        roll()
        compose.onNodeWithContentDescription(str(R.string.action_exit_game)).performClick()
        compose.waitForIdle()
        screenTitle(str(R.string.roll_title)).assertExists()
        poolNotation("3d6").assertExists()
        assertEquals(3, shownDice().size)
        assertTotalMatchesDice()
        // In free play the dice can be locked.
        trayDie(0).assertHasClickAction()
    }

    @Test
    fun pokerDiceAllowsThreeRollsWithHeldDice() {
        selectGame(GamePresets.POKER_DICE)
        rollButton().assertTextContains(str(R.string.action_roll))
        assertFalse(exists(hasText(str(R.string.action_new_round))))

        // First roll: five dice, two rerolls left.
        roll()
        val first = shownDice()
        assertEquals(5, first.size)
        rollButton().assertTextContains(str(R.string.action_roll_again, 2))
        compose.onNodeWithText(str(R.string.action_new_round)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.roll_hold_hint)).assertExists()
        assertTrue(bannerTexts().last().contains(str(R.string.outcome_poker_roll, 1, 3)))
        // The hand is still being built: no luck figure yet.
        assertFalse(exists(hasContentDescription(str(R.string.roll_luck, 0).substringBefore("0"), substring = true)))

        // Hold the first and the last die. The hint has done its job once a die is held.
        trayDie(0).performClick()
        trayDie(4).performClick()
        assertFalse(exists(hasText(str(R.string.roll_hold_hint))))
        assertEquals(listOf(true, false, false, false, true), shownDice().map { it.locked })

        roll()
        val second = shownDice()
        assertEquals(first[0].face, second[0].face)
        assertEquals(first[4].face, second[4].face)
        assertEquals(listOf(true, false, false, false, true), second.map { it.locked })
        rollButton().assertTextContains(str(R.string.action_roll_again, 1))
        assertTrue(bannerTexts().last().contains(str(R.string.outcome_poker_roll, 2, 3)))
        assertEquals(str(OutcomeFormatter.pokerHandRes(PokerDice.classify(second.map { it.face.toInt() }))), bannerTexts().first())

        // Release one, hold another, and take the last roll.
        trayDie(0).performClick()
        trayDie(2).performClick()
        roll()
        val third = shownDice()
        assertEquals(second[2].face, third[2].face)
        assertEquals(second[4].face, third[4].face)
        assertTrue(bannerTexts().last().contains(str(R.string.outcome_poker_roll, 3, 3)))
        assertTotalMatchesDice()

        // The round is over: no more holding, and the button starts a new round.
        rollButton().assertTextContains(str(R.string.action_roll))
        assertFalse(exists(hasText(str(R.string.action_new_round))))
        assertFalse(exists(hasText(str(R.string.roll_hold_hint))))
        trayDie(0).assertHasNoClickAction()

        roll()
        assertTrue(shownDice().none { it.locked })
        assertTrue(bannerTexts().last().contains(str(R.string.outcome_poker_roll, 1, 3)))
        rollButton().assertTextContains(str(R.string.action_roll_again, 2))

        // "New round" gives up the remaining rolls and releases the held dice.
        trayDie(1).performClick()
        compose.onNodeWithText(str(R.string.action_new_round)).performClick()
        awaitResult()
        assertTrue(shownDice().none { it.locked })
        assertTrue(bannerTexts().last().contains(str(R.string.outcome_poker_roll, 1, 3)))
        assertFalse(exists(hasContentDescription(str(R.string.roll_in_progress))))
    }
}
