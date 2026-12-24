package com.toytao.dice.ui

import android.hardware.Sensor
import android.hardware.SensorManager
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.WindowCompat
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

/** Every control on the settings tab, what it does, and that it is remembered. */
class SettingsFlowTest : MainActivityTestBase() {

    private val switches = listOf(
        R.string.settings_dynamic_color,
        R.string.settings_sound,
        R.string.settings_haptics,
        R.string.settings_shake,
        R.string.settings_keep_screen_on,
    )
    private val switchDefaults = listOf(false, true, true, true, false)

    private val themes = listOf(R.string.settings_theme_system, R.string.settings_theme_light, R.string.settings_theme_dark)
    private val speeds =
        listOf(R.string.settings_animation_fast, R.string.settings_animation_normal, R.string.settings_animation_off)
    private val colors = listOf(
        R.string.dice_color_ivory,
        R.string.dice_color_red,
        R.string.dice_color_blue,
        R.string.dice_color_green,
        R.string.dice_color_purple,
        R.string.dice_color_black,
    )

    private fun switch(label: Int): SemanticsNodeInteraction = compose.onNode(isToggleable() and hasText(str(label)))

    private fun chip(label: Int): SemanticsNodeInteraction = compose.onNode(isSelectable() and hasText(str(label)))

    private fun color(label: Int): SemanticsNodeInteraction =
        compose.onNode(isSelectable() and hasContentDescription(str(label)))

    private fun tap(node: SemanticsNodeInteraction) {
        node.performScrollTo().performClick()
        // The setting goes to disk and comes back through the DataStore flow.
        compose.waitForIdle()
    }

    private fun waitUntilSelected(node: SemanticsNodeInteraction) = waitFor("the choice to be saved") {
        node.fetchSemanticsNode().config.getOrElse(SemanticsProperties.Selected) { false }
    }

    private fun waitUntilToggled(node: SemanticsNodeInteraction, on: Boolean) = waitFor("the switch to be saved") {
        val state = node.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        (state == ToggleableState.On) == on
    }

    private fun anyViewKeepsScreenOn(view: View = compose.activity.window.decorView): Boolean =
        view.keepScreenOn || (view is ViewGroup && (0 until view.childCount).any { anyViewKeepsScreenOn(view.getChildAt(it)) })

    private fun lightStatusBarIcons(): Boolean = compose.activity.window.let { window ->
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars
    }

    @Test
    fun theDefaultsAreShown() {
        openTab(R.string.tab_settings)
        screenTitle(str(R.string.settings_title)).assertExists()
        chip(R.string.settings_theme_system).assertIsSelected()
        chip(R.string.settings_animation_normal).assertIsSelected()
        color(R.string.dice_color_ivory).assertIsSelected()
        switches.zip(switchDefaults).forEach { (label, on) -> if (on) switch(label).assertIsOn() else switch(label).assertIsOff() }
        val version = compose.activity.packageManager.getPackageInfo(compose.activity.packageName, 0).versionName.orEmpty()
        assertTrue("the version name is known", version.isNotEmpty())
        compose.onNodeWithText(str(R.string.settings_version, version)).performScrollTo().assertExists()
        compose.onNodeWithText(str(R.string.settings_about_text)).assertExists()
    }

    @Test
    fun everyControlTogglesAndIsRemembered() {
        openTab(R.string.tab_settings)

        // Each choice in turn becomes the selected one.
        for (group in listOf(themes, speeds)) {
            for (label in group + group.first()) {
                tap(chip(label))
                waitUntilSelected(chip(label))
                group.filter { it != label }.forEach { chip(it).assertIsNotSelected() }
            }
        }
        for (label in colors) {
            tap(color(label))
            waitUntilSelected(color(label))
            colors.filter { it != label }.forEach { color(it).assertIsNotSelected() }
        }
        // Each switch flips, and flips back.
        switches.zip(switchDefaults).forEach { (label, on) ->
            tap(switch(label))
            waitUntilToggled(switch(label), !on)
            tap(switch(label))
            waitUntilToggled(switch(label), on)
        }

        // Leave everything away from its default.
        tap(chip(R.string.settings_theme_dark))
        tap(chip(R.string.settings_animation_fast))
        tap(color(R.string.dice_color_purple))
        switches.forEach { tap(switch(it)) }
        switches.zip(switchDefaults).forEach { (label, on) -> waitUntilToggled(switch(label), !on) }

        fun assertChanged() {
            tab(R.string.tab_settings).assertIsSelected()
            chip(R.string.settings_theme_dark).assertIsSelected()
            chip(R.string.settings_animation_fast).assertIsSelected()
            color(R.string.dice_color_purple).assertIsSelected()
            switches.zip(switchDefaults).forEach { (label, on) ->
                if (on) switch(label).assertIsOff() else switch(label).assertIsOn()
            }
        }
        assertChanged()

        // A configuration change keeps them...
        recreate()
        assertChanged()

        // ...and so does closing the app: they come back from disk.
        restartProcess()
        openTab(R.string.tab_settings)
        assertChanged()
    }

    @Test
    fun theThemeChoiceReachesTheSystemBars() {
        assertTrue(lightStatusBarIcons())
        openTab(R.string.tab_settings)
        tap(chip(R.string.settings_theme_dark))
        waitFor("dark system bar icons") { !lightStatusBarIcons() }
        tap(chip(R.string.settings_theme_light))
        waitFor("light system bar icons") { lightStatusBarIcons() }
    }

    @Test
    fun withAnimationOffTheTotalIsThereAtOnce() {
        openTab(R.string.tab_settings)
        tap(chip(R.string.settings_animation_off))
        waitUntilSelected(chip(R.string.settings_animation_off))
        openTab(R.string.tab_roll)
        addDie(DieType.D6, times = 3)
        rollButton().performClick()
        // No clock is advanced: the result must already be on the table.
        compose.waitForIdle()
        assertFalse(exists(hasContentDescription(str(R.string.roll_in_progress))))
        assertEquals(3, shownDice().size)
        assertTotalMatchesDice()
    }

    @Test
    fun keepScreenOnSetsTheWindowFlagOnlyWhileItIsOn() {
        assertFalse(anyViewKeepsScreenOn())
        openTab(R.string.tab_settings)
        tap(switch(R.string.settings_keep_screen_on))
        waitFor("the screen to be kept on") { anyViewKeepsScreenOn() }
        tap(switch(R.string.settings_keep_screen_on))
        waitFor("the screen to be released") { !anyViewKeepsScreenOn() }
    }

    @Test
    fun theEmptyTableHintFollowsTheShakeSetting() {
        addDie(DieType.D6)
        compose.onNodeWithText(str(R.string.roll_ready_shake_hint)).assertExists()
        openTab(R.string.tab_settings)
        tap(switch(R.string.settings_shake))
        waitUntilToggled(switch(R.string.settings_shake), false)
        openTab(R.string.tab_roll)
        compose.onNodeWithText(str(R.string.roll_ready_hint)).assertExists()
    }

    @Test
    fun shakingTheDeviceRollsOnTheRollTabOnly() {
        val manager = compose.activity.getSystemService(SensorManager::class.java)
        val accelerometer = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
        shadowOf(manager).addSensor(accelerometer)
        var timestamp = 0L
        fun shake() {
            timestamp += 2_000_000_000L
            val event = SensorEventBuilder.newBuilder()
                .setSensor(accelerometer)
                .setTimestamp(timestamp)
                .setValues(floatArrayOf(30f, 30f, 30f))
                .build()
            compose.runOnUiThread { shadowOf(manager).sendSensorEventToListeners(event) }
        }

        addDie(DieType.D6, times = 2)
        // The listener is registered when the roll tab is (re)entered, now that a sensor exists.
        openTab(R.string.tab_games)
        shake()
        compose.waitForIdle()
        openTab(R.string.tab_roll)
        assertTrue("a shake on another tab must not roll", shownDice().isEmpty())

        shake()
        awaitResult()
        assertEquals(2, shownDice().size)
        val first = assertTotalMatchesDice()
        openTab(R.string.tab_history)
        waitFor("one roll in the history") { exists(hasText("1") and hasText(str(R.string.stats_rolls))) }
        assertTrue(first in 2..12)

        // A shake while a dialog is open must not roll behind it.
        openTab(R.string.tab_roll)
        compose.onNodeWithContentDescription(str(R.string.roll_custom_die)).performScrollTo().performClick()
        dialogField().assertExists()
        shake()
        advance(1_500)
        dialogButton(R.string.action_cancel).performClick()
        compose.waitForIdle()
        assertEquals(first, assertTotalMatchesDice())
        // With the dialog gone, shaking works again.
        shake()
        awaitResult()
        openTab(R.string.tab_history)
        waitFor("two rolls in the history") { exists(hasText("2") and hasText(str(R.string.stats_rolls))) }

        // Switched off, a shake does nothing.
        openTab(R.string.tab_settings)
        tap(switch(R.string.settings_shake))
        waitUntilToggled(switch(R.string.settings_shake), false)
        openTab(R.string.tab_roll)
        shake()
        advance(1_500)
        openTab(R.string.tab_history)
        waitFor("two rolls in the history") { exists(hasText("2") and hasText(str(R.string.stats_rolls))) }
    }
}
