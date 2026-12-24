package com.toytao.dice.screenshots

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GamePreset
import com.toytao.dice.core.GamePresets
import com.toytao.dice.ui.MainActivityTestBase
import com.toytao.dice.ui.games.GameInfo
import java.io.File
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Records PNGs of the real app for a human to look at. Nothing is compared, so these can never
 * fail a build because a pixel moved; they are left out of the normal test run and recorded with
 *
 *     ./gradlew :app:testDebugUnitTest -Pscreenshots [-Pscreenshots.dir=/some/dir]
 *
 * The dice are really rolled, so the numbers differ from one recording to the next.
 */
class ScreenshotTest : MainActivityTestBase() {

    private fun shoot(name: String) {
        compose.waitForIdle()
        val directory = File(System.getProperty("screenshots.dir") ?: "build/outputs/screenshots")
        directory.mkdirs()
        captureScreenRoboImage(File(directory, "$name.png").path)
    }

    private fun scrollToTop() {
        compose.onNodeWithContentDescription(str(R.string.action_clear)).performScrollTo()
        compose.waitForIdle()
    }

    private fun addMixedPool() {
        addDie(DieType.D4)
        addDie(DieType.D6, times = 3)
        addDie(DieType.D8)
        addDie(DieType.D10)
        addDie(DieType.D12)
        addDie(DieType.D20)
        addDie(DieType.D100)
        addDie(DieType.Coin)
        addDie(DieType.Fudge)
    }

    private fun rollMixedPool() {
        addMixedPool()
        roll()
        // The luck meter arrives from a background thread.
        waitFor("the luck meter") { exists(hasContentDescription(str(R.string.roll_luck, 0).substringBefore("0"), substring = true)) }
        scrollToTop()
    }

    private fun selectGame(game: GamePreset) {
        openTab(R.string.tab_games)
        scrollListTo(hasText(str(GameInfo.titleRes(game.rule))))
        compose.onNode(hasClickAction() and hasText(str(GameInfo.titleRes(game.rule)))).performClick()
        compose.waitForIdle()
    }

    private fun savePreset(name: String) {
        compose.onNodeWithContentDescription(str(R.string.action_save_preset)).performScrollTo().performClick()
        dialogField().performTextInput(name)
        dialogButton(R.string.action_save).performClick()
        compose.waitForIdle()
    }

    // ---- Thai, light theme ---------------------------------------------------------------

    @Test
    fun rollEmpty() = shoot("01_roll_empty_th_light")

    @Test
    fun rollMixedResult() {
        rollMixedPool()
        shoot("02_roll_mixed_result_th_light")
    }

    @Test
    fun rollWithLockedDice() {
        rollMixedPool()
        for (index in listOf(1, 4, 7, 8)) trayDie(index).performClick()
        shoot("03_roll_locked_dice_th_light")
    }

    @Test
    fun hiLoWithOutcome() {
        selectGame(GamePresets.HI_LO)
        roll()
        shoot("04_game_hilo_outcome_th_light")
    }

    @Test
    fun pokerDiceMidFlow() {
        selectGame(GamePresets.POKER_DICE)
        roll()
        trayDie(0).performClick()
        trayDie(3).performClick()
        roll()
        shoot("05_game_poker_dice_second_roll_th_light")
    }

    @Test
    fun gamesTab() {
        typeNotation("2d8+1d4+2")
        savePreset("ดาบเพลิง")
        selectGame(GamePresets.HI_LO)
        // The snackbar of the save has gone by the time the list is shown.
        advance(5_000)
        openTab(R.string.tab_games)
        shoot("06_games_tab_th_light")
        scrollListTo(hasText("ดาบเพลิง"))
        shoot("06b_games_tab_saved_sets_th_light")
    }

    @Test
    fun historyWithStats() {
        addDie(DieType.D6, times = 3)
        repeat(6) { roll() }
        addDie(DieType.D20)
        roll()
        selectGame(GamePresets.HI_LO)
        roll()
        selectGame(GamePresets.COIN_FLIP)
        roll()
        openTab(R.string.tab_history)
        waitFor("the average luck") { exists(hasText(str(R.string.stats_luck))) }
        shoot("07_history_stats_th_light")
    }

    @Test
    fun settingsTab() {
        openTab(R.string.tab_settings)
        shoot("08_settings_th_light")
        compose.onNodeWithText(str(R.string.settings_about_text)).performScrollTo()
        shoot("08b_settings_bottom_th_light")
    }

    // ---- Dark theme ----------------------------------------------------------------------

    @Test
    @Config(qualifiers = "+night")
    fun rollMixedResultDark() {
        rollMixedPool()
        shoot("09_roll_mixed_result_th_dark")
    }

    @Test
    @Config(qualifiers = "+night")
    fun gamesTabDark() {
        selectGame(GamePresets.POKER_DICE)
        openTab(R.string.tab_games)
        shoot("10_games_tab_th_dark")
    }

    // ---- English -------------------------------------------------------------------------

    @Test
    @Config(qualifiers = "+en")
    fun rollMixedResultEnglish() {
        rollMixedPool()
        shoot("11_roll_mixed_result_en_light")
    }

    @Test
    @Config(qualifiers = "+en")
    fun gamesTabEnglish() {
        selectGame(GamePresets.D20_ADVANTAGE)
        openTab(R.string.tab_games)
        shoot("12_games_tab_en_light")
    }

    // ---- Other screen shapes -------------------------------------------------------------

    @Test
    @Config(qualifiers = "+w320dp-h568dp")
    fun rollResultOnASmallScreen() {
        rollMixedPool()
        shoot("13_roll_mixed_result_small_320x568_th_light")
        compose.onNodeWithContentDescription(str(R.string.cd_modifier_increase)).performScrollTo()
        shoot("13b_roll_controls_small_320x568_th_light")
    }

    @Test
    @Config(qualifiers = "+w915dp-h412dp-land")
    fun rollResultInLandscape() {
        rollMixedPool()
        // Two panes scroll on their own: the table on the left, the controls on the right.
        // Both are shown from the very top, as they are when the screen opens.
        compose.onNode(hasScrollAction() and hasAnyDescendant(hasSetTextAction()))
            .performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy -> scrollBy(0f, -100_000f) }
        shoot("14_roll_mixed_result_landscape_th_light")
        compose.onNodeWithText(str(R.string.roll_lock_hint)).performScrollTo()
        shoot("14b_roll_total_landscape_th_light")
    }

    @Test
    fun fortyDiceInTheTray() {
        typeNotation("40d6")
        roll()
        scrollToTop()
        shoot("15_roll_40_dice_th_light")
    }

    // ---- Dialogs and messages ------------------------------------------------------------

    @Test
    fun customDieDialog() {
        addDie(DieType.D6, times = 2)
        compose.onNodeWithContentDescription(str(R.string.roll_custom_die)).performScrollTo().performClick()
        dialogField().performTextInput("30")
        shoot("16_custom_die_dialog_th_light")
    }

    @Test
    fun savedMessageAndNotationError() {
        typeNotation("2d6+1d20-3")
        savePreset("ชุดประจำ")
        waitForText(str(R.string.message_preset_saved))
        shoot("17_preset_saved_message_th_light")
        typeNotation("2d6+1d20-")
        shoot("18_notation_error_th_light")
    }
}
