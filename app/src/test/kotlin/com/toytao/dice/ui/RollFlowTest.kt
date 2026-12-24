package com.toytao.dice.ui

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.toytao.dice.R
import com.toytao.dice.core.DicePool
import com.toytao.dice.core.DieType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Free play on the roll screen, driven through the real activity. */
class RollFlowTest : MainActivityTestBase() {

    private fun poolCount(type: DieType, count: Int) =
        compose.onNodeWithContentDescription(plural(R.plurals.cd_die_in_pool, count, dieName(type), count))

    private fun modifierValue(shown: String) =
        compose.onNodeWithContentDescription(str(R.string.cd_modifier_value, shown))

    @Test
    fun launchShowsAnEmptyTableThatCannotBeRolled() {
        screenTitle(str(R.string.roll_title)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.roll_empty_pool_hint)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.pool_empty)).assertIsDisplayed()
        rollButton().assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithContentDescription(str(R.string.action_save_preset)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(str(R.string.action_clear)).assertIsNotEnabled()
        for (label in listOf(R.string.tab_roll, R.string.tab_games, R.string.tab_history, R.string.tab_settings)) {
            tab(label).assertIsDisplayed()
        }
        // Every standard die has a counter with a disabled minus button.
        for (type in DieType.standard) {
            poolCount(type, 0).assertExists()
            compose.onNodeWithContentDescription(str(R.string.cd_remove_die, dieName(type))).assertIsNotEnabled()
        }
    }

    @Test
    fun plusAndMinusChangeThePool() {
        addDie(DieType.D6, times = 2)
        addDie(DieType.D20)
        addDie(DieType.D4)
        poolNotation("2d6+1d20+1d4").assertExists()
        poolCount(DieType.D6, 2).assertExists()
        poolCount(DieType.D20, 1).assertExists()
        compose.onNodeWithText(plural(R.plurals.pool_dice_count, 4, 4, DicePool.MAX_DICE), substring = true).assertExists()
        compose.onNodeWithText(str(R.string.pool_range, "4", "36"), substring = true).assertExists()
        // The notation field follows the buttons.
        notationField().assertTextContains("2d6+1d20+1d4")
        rollButton().assertIsEnabled()

        removeDie(DieType.D4)
        removeDie(DieType.D6)
        poolNotation("1d6+1d20").assertExists()
        poolCount(DieType.D4, 0).assertExists()
        compose.onNodeWithContentDescription(str(R.string.cd_remove_die, "D4")).assertIsNotEnabled()

        // The average is computed off the main thread and arrives a little later.
        waitFor("the average") { exists(hasText(str(R.string.pool_average, "14"), substring = true)) }

        removeDie(DieType.D6)
        removeDie(DieType.D20)
        compose.onNodeWithText(str(R.string.pool_empty)).assertExists()
        rollButton().assertIsNotEnabled()
    }

    @Test
    fun rollingAMixedPoolShowsEveryDieAndTheirTotal() {
        addDie(DieType.D4)
        addDie(DieType.D6, times = 3)
        addDie(DieType.D8)
        addDie(DieType.D10)
        addDie(DieType.D12)
        addDie(DieType.D20)
        addDie(DieType.D100)
        addDie(DieType.Coin)
        addDie(DieType.Fudge)

        rollButton().performClick()
        // While the dice tumble the total is hidden and the button cannot be pressed again.
        compose.onNodeWithContentDescription(str(R.string.roll_in_progress)).assertExists()
        rollButton().assertIsNotEnabled()
        awaitResult()

        val dice = shownDice()
        assertEquals(
            listOf("D4", "D6", "D6", "D6", "D8", "D10", "D12", "D20", "D100", dieName(DieType.Coin), dieName(DieType.Fudge)),
            dice.map { it.name },
        )
        val total = assertTotalMatchesDice()
        // The sum is spelled out under the total.
        compose.onNodeWithText("=\u00A0${signed(total)}", substring = true).assertExists()
        // The pool is written below the table, so the label does not repeat it...
        compose.onNodeWithText(str(R.string.roll_total_label_plain)).assertExists()
        // ...until the pool changes and the dice on the table are no longer that pool.
        addDie(DieType.D4)
        compose.onNodeWithText(str(R.string.roll_total_label, shown("1d4+3d6+1d8+1d10+1d12+1d20+1d100+1dC+1dF"))).assertExists()
        removeDie(DieType.D4)
        compose.onNodeWithText(str(R.string.roll_total_label_plain)).assertExists()
        rollButton().assertIsEnabled()

        // Rolling again replaces the dice and the total still adds up.
        repeat(3) {
            roll()
            assertEquals(11, shownDice().size)
            assertTotalMatchesDice()
        }
    }

    @Test
    fun aLockedDieSurvivesRerolls() {
        typeNotation("3d100+3d20")
        roll()
        val before = shownDice()
        assertEquals(6, before.size)
        assertTrue(before.none { it.locked })
        compose.onNodeWithText(str(R.string.roll_lock_hint)).assertExists()
        assertFalse(exists(hasText(str(R.string.action_reroll_unlocked))))

        trayDie(0).performClick()
        trayDie(4).performClick()
        assertEquals(listOf(true, false, false, false, true, false), shownDice().map { it.locked })
        assertFalse(exists(hasText(str(R.string.roll_lock_hint))))
        compose.onNodeWithText(str(R.string.action_reroll_unlocked)).assertIsDisplayed()

        repeat(4) {
            compose.onNodeWithText(str(R.string.action_reroll_unlocked)).performClick()
            awaitResult()
            val after = shownDice()
            assertEquals(before[0].face, after[0].face)
            assertEquals(before[4].face, after[4].face)
            assertEquals(listOf(true, false, false, false, true, false), after.map { it.locked })
            assertTotalMatchesDice()
        }
        // Unlocking brings the dice back into play.
        trayDie(0).performClick()
        trayDie(4).performClick()
        assertTrue(shownDice().none { it.locked })
        assertFalse(exists(hasText(str(R.string.action_reroll_unlocked))))

        // The big button always rolls everything.
        trayDie(1).performClick()
        roll()
        assertTrue(shownDice().none { it.locked })
        assertTotalMatchesDice()
    }

    @Test
    fun aSingleDieCannotBeLocked() {
        addDie(DieType.D20)
        roll()
        trayDie(0).assertHasNoClickAction()
        assertFalse(exists(hasText(str(R.string.roll_lock_hint))))
        addDie(DieType.D20)
        // The dice on the table no longer match the pool, so they are not lockable either.
        trayDie(0).assertHasNoClickAction()
        roll()
        trayDie(0).assertHasClickAction()
    }

    @Test
    fun theModifierIsAddedToTheTotal() {
        addDie(DieType.D6, times = 2)
        val plus = compose.onNodeWithContentDescription(str(R.string.cd_modifier_increase))
        val minus = compose.onNodeWithContentDescription(str(R.string.cd_modifier_decrease))
        plus.performScrollTo()
        repeat(3) { plus.performClick() }
        modifierValue("+3").assertExists()
        poolNotation("2d6+3").assertExists()
        roll()
        val total = assertTotalMatchesDice(modifier = 3)
        compose.onNodeWithText("+\u00A03\u00A0=\u00A0$total", substring = true).assertExists()

        minus.performScrollTo()
        repeat(8) { minus.performClick() }
        modifierValue("\u22125").assertExists()
        poolNotation("2d6-5").assertExists()
        roll()
        val negative = assertTotalMatchesDice(modifier = -5)
        compose.onNodeWithText("\u2212\u00A05\u00A0=\u00A0${signed(negative)}", substring = true).assertExists()
    }

    @Test
    fun aTypedFormulaBecomesThePool() {
        typeNotation("2d6+1d20-3")
        poolCount(DieType.D6, 2).assertExists()
        poolCount(DieType.D20, 1).assertExists()
        modifierValue("\u22123").assertExists()
        compose.onNodeWithText(str(R.string.notation_help)).assertExists()
        roll()
        assertEquals(listOf("D6", "D6", "D20"), shownDice().map { it.name })
        assertTotalMatchesDice(modifier = -3)

        // Keep-highest drops the lowest die, which does not count.
        typeNotation("4d6kh3")
        roll()
        val dice = shownDice()
        assertEquals(1, dice.count { it.dropped })
        val dropped = dice.first { it.dropped }
        assertTrue(dice.filter { !it.dropped }.all { it.face.toInt() >= dropped.face.toInt() })
        assertTotalMatchesDice()
        compose.onNodeWithText(str(R.string.roll_dropped, dropped.face)).assertExists()

        // Other spellings the help line promises.
        typeNotation("d%")
        poolCount(DieType.D100, 1).assertExists()
        typeNotation("4dF")
        poolCount(DieType.Fudge, 4).assertExists()
        roll()
        assertTotalMatchesDice()

        // Emptying the field empties the pool.
        typeNotation("")
        compose.onNodeWithText(str(R.string.pool_empty)).assertExists()
        rollButton().assertIsNotEnabled()
    }

    @Test
    fun anInvalidFormulaShowsWhyAndKeepsThePool() {
        typeNotation("2d6")
        val cases = mapOf(
            "2d6+" to R.string.notation_error_syntax,
            "hello" to R.string.notation_error_syntax,
            "50d6" to R.string.notation_error_count,
            "30d6+30d8" to R.string.notation_error_too_many,
            "2d5000" to R.string.notation_error_sides,
            "2d6kh5" to R.string.notation_error_keep,
            "2d6-1d4" to R.string.notation_error_negative_dice,
            "5" to R.string.notation_error_no_dice,
        )
        for ((input, error) in cases) {
            typeNotation(input)
            assertTrue("$input should show ${str(error)}", exists(hasText(str(error))))
            // The pool of the last valid formula stays, and can still be rolled.
            poolNotation("2d6").assertExists()
            notationField().assertTextContains(input)
        }
        roll()
        assertEquals(2, shownDice().size)
        // A valid formula clears the error.
        typeNotation("1d8")
        assertFalse(exists(hasText(str(R.string.notation_error_no_dice))))
        compose.onNodeWithText(str(R.string.notation_help)).assertExists()
        // Changing the pool with the buttons rewrites the field.
        typeNotation("1d8+")
        addDie(DieType.D8)
        notationField().assertTextContains("2d8")
        assertFalse(exists(hasText(str(R.string.notation_error_syntax))))
    }

    @Test
    fun theCustomDieDialogAddsADieWithAnyNumberOfSides() {
        val open = compose.onNodeWithContentDescription(str(R.string.roll_custom_die))
        open.performScrollTo().performClick()
        compose.onNode(isDialog()).assertExists()
        inDialog(hasText(str(R.string.dialog_custom_die_title))).assertExists()
        inDialog(hasText(str(R.string.dialog_custom_die_help, 2, 1000))).assertExists()
        dialogButton(R.string.action_add).assertIsNotEnabled()

        for (bad in listOf("1", "0", "1001", "abc")) {
            dialogField().performTextReplacement(bad)
            dialogButton(R.string.action_add).assertIsNotEnabled()
        }
        // No more than four characters are taken.
        dialogField().performTextReplacement("12345")
        dialogField().assertTextContains("1234")

        dialogField().performTextReplacement("7")
        dialogButton(R.string.action_add).assertIsEnabled().performClick()
        compose.waitForIdle()
        assertFalse(exists(isDialog()))
        poolCount(DieType.Custom(7), 1).assertExists()
        poolNotation("1d7").assertExists()

        // The new die has its own counter, so more can be added. The keyboard's Done also confirms.
        addDie(DieType.Custom(7))
        open.performScrollTo().performClick()
        dialogField().performTextInput("30")
        dialogField().performImeAction()
        compose.waitForIdle()
        assertFalse(exists(isDialog()))
        poolNotation("2d7+1d30").assertExists()

        // A number that is a standard die adds that die.
        open.performScrollTo().performClick()
        dialogField().performTextInput("20")
        dialogButton(R.string.action_add).performClick()
        poolCount(DieType.D20, 1).assertExists()

        // Cancel changes nothing.
        open.performScrollTo().performClick()
        dialogField().performTextInput("9")
        dialogButton(R.string.action_cancel).performClick()
        compose.waitForIdle()
        assertFalse(exists(isDialog()))
        poolNotation("2d7+1d30+1d20").assertExists()

        roll()
        val dice = shownDice()
        assertEquals(listOf("D7", "D7", "D30", "D20"), dice.map { it.name })
        assertTrue(dice[0].face.toInt() in 1..7 && dice[2].face.toInt() in 1..30)
        assertTotalMatchesDice()

        // Removing the last custom die removes its counter.
        removeDie(DieType.Custom(30))
        assertFalse(exists(hasContentDescription(str(R.string.cd_add_die, "D30"))))
    }

    @Test
    fun fortyDiceIsTheLimit() {
        typeNotation("40d6")
        compose.onNodeWithText(plural(R.plurals.pool_dice_count, 40, 40, DicePool.MAX_DICE), substring = true).assertExists()
        for (type in DieType.standard) {
            compose.onNodeWithContentDescription(str(R.string.cd_add_die, dieName(type))).assertIsNotEnabled()
        }
        compose.onNodeWithContentDescription(str(R.string.roll_custom_die)).assertIsNotEnabled()
        roll()
        assertEquals(40, shownDice().size)
        val total = assertTotalMatchesDice()
        assertTrue(total in 40..240)
        // Forty values are not listed, and "134 = 134" would say nothing.
        assertFalse(exists(hasText("= $total", substring = true)))
        removeDie(DieType.D6)
        compose.onNodeWithContentDescription(str(R.string.cd_add_die, "D8")).assertIsEnabled()
    }

    @Test
    fun coinsAreReadAsHeadsAndTails() {
        addDie(DieType.Coin)
        roll()
        val coin = shownDice().single()
        assertTrue(coin.face == str(R.string.coin_heads) || coin.face == str(R.string.coin_tails))
        // The result is a word, not 1 or 0.
        compose.onNode(hasContentDescription(coin.face) and hasText(coin.face)).assertExists()

        addDie(DieType.Coin, times = 2)
        roll()
        val heads = shownDice().count { it.face == str(R.string.coin_heads) }
        compose.onNodeWithContentDescription(str(R.string.outcome_coin_count, heads, 3 - heads)).assertExists()
    }

    @Test
    fun clearEmptiesThePoolAndTheTable() {
        addDie(DieType.D6, times = 2)
        roll()
        compose.onNodeWithContentDescription(str(R.string.action_clear)).performClick()
        compose.waitForIdle()
        assertTrue(shownDice().isEmpty())
        compose.onNodeWithText(str(R.string.pool_empty)).assertExists()
        compose.onNodeWithText(str(R.string.roll_empty_pool_hint)).assertExists()
        assertFalse(exists(hasClickAction() and hasText(str(R.string.action_reroll_unlocked))))
    }

    @Test
    fun clearingCanBeUndoneUntilNewDiceArePicked() {
        typeNotation("2d6+3")
        roll()
        val dice = shownDice()
        val total = assertTotalMatchesDice(modifier = 3)
        compose.onNodeWithContentDescription(str(R.string.action_clear)).performClick()
        waitForText(str(R.string.message_pool_cleared))
        assertTrue(shownDice().isEmpty())

        // Undo brings back the pool, the dice and the total, without rolling again.
        compose.onNode(hasClickAction() and hasText(str(R.string.action_undo))).performClick()
        compose.waitForIdle()
        poolNotation("2d6+3").assertExists()
        notationField().assertTextContains("2d6+3")
        assertEquals(dice, shownDice())
        assertEquals(total, assertTotalMatchesDice(modifier = 3))
        assertFalse(exists(hasContentDescription(str(R.string.roll_in_progress))))

        // After new dice were picked, an old undo must not replace them.
        compose.onNodeWithContentDescription(str(R.string.action_clear)).performClick()
        waitForText(str(R.string.message_pool_cleared))
        addDie(DieType.D20)
        compose.onNode(hasClickAction() and hasText(str(R.string.action_undo))).performClick()
        compose.waitForIdle()
        poolNotation("1d20").assertExists()
        assertTrue(shownDice().isEmpty())
    }
}
