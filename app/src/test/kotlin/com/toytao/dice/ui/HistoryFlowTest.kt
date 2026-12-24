package com.toytao.dice.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GamePresets
import com.toytao.dice.ui.games.GameInfo
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The history tab: what was rolled, the statistics, and clearing it all. */
class HistoryFlowTest : MainActivityTestBase() {

    private fun clearButton() = compose.onNodeWithContentDescription(str(R.string.action_clear_history))

    /** A statistics tile reads as one node: the value, then its label. */
    private fun statTile(value: String, label: Int): SemanticsNodeInteraction {
        val matcher = hasText(value) and hasText(str(label))
        // The statistics are computed off the main thread.
        waitFor("$value ${str(label)}") { exists(matcher) }
        return compose.onNode(matcher)
    }

    @Test
    fun anEmptyHistorySaysSo() {
        openTab(R.string.tab_history)
        screenTitle(str(R.string.history_title)).assertExists()
        compose.onNodeWithText(str(R.string.history_empty)).assertExists()
        clearButton().assertIsNotEnabled()
        assertFalse(exists(hasText(str(R.string.history_stats_header))))
    }

    @Test
    fun rollsAreListedNewestFirstWithStatistics() {
        typeNotation("2d6+1")
        val totals = ArrayList<Int>()
        repeat(3) {
            roll()
            totals.add(assertTotalMatchesDice(modifier = 1))
        }
        val lastDice = shownDice()

        openTab(R.string.tab_history)
        compose.onNodeWithText(str(R.string.history_stats_header)).assertExists()
        compose.onNodeWithText(str(R.string.history_list_header)).assertExists()
        statTile("3", R.string.stats_rolls).assertExists()
        statTile("6", R.string.stats_dice).assertExists()
        val average = String.format(Locale.getDefault(), "%.1f", totals.average())
        statTile(average, R.string.stats_average).assertExists()
        // Luck is worked out in the background and joins the tiles when it is ready.
        waitFor("the average luck") { exists(hasText(str(R.string.stats_luck))) }
        // Six d6 so far, so the chart is about the d6.
        compose.onNodeWithText(plural(R.plurals.stats_chart_title, 6, "D6", 6)).assertExists()
        compose.onNodeWithContentDescription(str(R.string.cd_frequency_chart, "D6")).assertExists()

        // Three rows, each with its notation and total; the newest is on top.
        assertEquals(3, compose.onAllNodes(hasText(shown("2d6+1"))).fetchSemanticsNodes().size)
        val listed = shownDice()
        assertEquals(6, listed.size)
        assertEquals(lastDice.map { it.face }, listed.take(2).map { it.face })
        val shownTotals = compose.onAllNodes(hasContentDescription(str(R.string.cd_total, ""), substring = true))
            .fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].first().text.toInt() }
        assertEquals(totals.reversed(), shownTotals)
        clearButton().assertIsEnabled()
    }

    @Test
    fun gameRollsCarryTheirVerdictAndCoinsTheirSide() {
        openTab(R.string.tab_games)
        compose.onNode(hasText(str(GameInfo.titleRes(GamePresets.HI_LO.rule))) and hasClickAction())
            .performClick()
        roll()
        val verdict = bannerTexts()
        compose.onNodeWithContentDescription(str(R.string.action_clear)).performClick()
        addDie(DieType.Coin)
        roll()
        val side = shownDice().single().face
        typeNotation("40d6")
        roll()

        openTab(R.string.tab_history)
        // 40 dice: twelve are drawn and the rest is counted.
        compose.onNodeWithText(str(R.string.history_more_dice, 28)).assertExists()
        scrollListTo(hasText("1dC"))
        compose.onNode(hasContentDescription(side) and hasText(side)).assertExists()
        val hiLoRow = str(GameInfo.titleRes(GamePresets.HI_LO.rule)) + " · 3d6"
        scrollListTo(hasText(hiLoRow))
        compose.onNodeWithText(hiLoRow).assertExists()
        compose.onNodeWithText(verdict.joinToString(" · ")).assertExists()
        statTile("3", R.string.stats_rolls).assertExists()
        statTile("44", R.string.stats_dice).assertExists()
    }

    @Test
    fun clearingAsksFirstAndThenEmptiesEverything() {
        addDie(DieType.D6, times = 2)
        roll()
        roll()
        openTab(R.string.tab_history)
        clearButton().performClick()
        inDialog(hasText(str(R.string.dialog_clear_history_title))).assertExists()
        inDialog(hasText(str(R.string.dialog_clear_history_message))).assertExists()

        // Cancel keeps the history.
        dialogButton(R.string.action_cancel).performClick()
        compose.waitForIdle()
        assertFalse(exists(isDialog()))
        assertEquals(4, shownDice().size)

        clearButton().performClick()
        dialogButton(R.string.action_clear_history).performClick()
        compose.waitForIdle()
        assertFalse(exists(isDialog()))
        compose.onNodeWithText(str(R.string.history_empty)).assertExists()
        assertTrue(shownDice().isEmpty())
        clearButton().assertIsNotEnabled()
        waitForText(str(R.string.message_history_cleared))

        // The table keeps its dice, and the next roll starts a new history.
        openTab(R.string.tab_roll)
        assertEquals(2, shownDice().size)
        roll()
        openTab(R.string.tab_history)
        statTile("1", R.string.stats_rolls).assertExists()

        // It stays cleared after the app is closed and opened again.
        restartProcess()
        openTab(R.string.tab_history)
        statTile("1", R.string.stats_rolls).assertExists()
        assertEquals(2, shownDice().size)
    }

    @Test
    fun backReturnsToTheRollTab() {
        openTab(R.string.tab_history)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        screenTitle(str(R.string.roll_title)).assertExists()
        assertFalse(compose.activity.isFinishing)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertTrue(compose.activity.isFinishing)
    }
}
