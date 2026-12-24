package com.toytao.dice.ui

import android.app.Application
import android.os.Looper
import android.os.MessageQueue
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.toytao.dice.MainActivity
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.ui.roll.wrappableNotation
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** A die on the table as the user (or a screen reader) perceives it. */
data class ShownDie(val name: String, val face: String, val locked: Boolean, val dropped: Boolean)

/**
 * Starts the real [MainActivity] under Robolectric and offers the gestures a user makes, so the
 * tests read as user flows. Nothing of the app is replaced: the view model, the files, the
 * DataStore and the random numbers are the real ones.
 *
 * Two clocks are involved. Compose animations follow the test's main clock; the view model's
 * delays are Handler messages on Robolectric's looper. [advance] moves both.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class MainActivityTestBase {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    /** A second activity started by [restartProcess]; closed after the test. */
    private var relaunched: ActivityScenario<MainActivity>? = null

    /**
     * Under Robolectric a dialog window is laid out once and then never drawn again, so a Compose
     * dialog whose content changes size after the first frame (a text field taking focus, an
     * error line appearing) would wait for a layout pass forever and no test would get past
     * `waitForIdle`. This does the pass a real device does on its next frame, whenever the main
     * looper runs dry.
     */
    private val layoutPendingRoots = MessageQueue.IdleHandler {
        for (window in WindowInspector.getGlobalWindowViews()) layoutPending(window)
        true
    }

    private fun layoutPending(view: View) {
        if (view is ViewRootForTest) {
            if (view.hasPendingMeasureOrLayout) view.measureAndLayoutForTest()
        } else if (view is ViewGroup) {
            for (index in 0 until view.childCount) layoutPending(view.getChildAt(index))
        }
    }

    @Before
    fun waitForFirstFrame() {
        Looper.myQueue().addIdleHandler(layoutPendingRoots)
        waitForApp()
    }

    @After
    fun tearDown() {
        Looper.myQueue().removeIdleHandler(layoutPendingRoots)
        relaunched?.close()
        relaunched = null
        forgetSettingsDataStore()
        forgetViewModelFactory()
    }

    // ---- Strings ------------------------------------------------------------------------

    private val context: Application get() = ApplicationProvider.getApplicationContext()

    fun str(@StringRes id: Int, vararg args: Any): String =
        if (args.isEmpty()) context.getString(id) else context.getString(id, *args)

    fun plural(@PluralsRes id: Int, quantity: Int, vararg args: Any): String =
        context.resources.getQuantityString(id, quantity, *args)

    fun dieName(type: DieType): String = when (type) {
        DieType.Coin -> str(R.string.die_name_coin)
        DieType.Fudge -> str(R.string.die_name_fudge)
        else -> type.notation.uppercase()
    }

    // ---- Time ---------------------------------------------------------------------------

    /** Lets [millis] pass for both the Compose animations and the view model's delays. */
    fun advance(millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(millis, TimeUnit.MILLISECONDS)
        compose.mainClock.advanceTimeBy(millis)
        compose.waitForIdle()
    }

    /** Polls until [condition] holds; background threads (file I/O, statistics) get time to finish. */
    fun waitFor(what: String, timeoutMillis: Long = 15_000, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
        while (true) {
            shadowOf(Looper.getMainLooper()).idleFor(20, TimeUnit.MILLISECONDS)
            compose.mainClock.advanceTimeBy(20)
            compose.waitForIdle()
            if (condition()) return
            if (System.nanoTime() > deadline) throw AssertionError("Timed out waiting for: $what")
            Thread.sleep(10)
        }
    }

    /** The first frame is drawn once the stored settings have been read from disk. */
    fun waitForApp() = waitFor("the app to show its tabs") { exists(isSelectable() and hasText(str(R.string.tab_games))) }

    fun exists(matcher: SemanticsMatcher): Boolean = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    fun waitForText(text: String, substring: Boolean = false) =
        waitFor("text \"$text\"") { exists(hasText(text, substring = substring)) }

    // ---- Navigation ---------------------------------------------------------------------

    /** The large title of a screen (the tab below it carries the same word). */
    fun screenTitle(text: String): SemanticsNodeInteraction =
        compose.onNode(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

    fun tab(@StringRes label: Int): SemanticsNodeInteraction = compose.onNode(isSelectable() and hasText(str(label)))

    fun openTab(@StringRes label: Int) {
        tab(label).performClick()
        compose.waitForIdle()
    }

    /** Destroys and recreates the activity the way a configuration change does. */
    fun recreate() {
        (relaunched ?: compose.activityRule.scenario).recreate()
        waitForApp()
    }

    /**
     * The closest thing to killing the process: the activity is finished (which clears the view
     * model), the settings DataStore is dropped, and a new activity reads everything from disk.
     */
    fun restartProcess() {
        // Pending debounced writes (the last pool) are flushed first.
        advance(1_000)
        // The view model writes this file one last time when it is cleared, after every save
        // requested before it (the repository writes in order). Removing it first makes its
        // return the sign that all files are complete.
        val lastWrite = File(context.filesDir, "dice/last_pool.json")
        lastWrite.delete()
        (relaunched ?: compose.activityRule.scenario).close()
        waitForFile(lastWrite)
        forgetSettingsDataStore()
        relaunched = ActivityScenario.launch(MainActivity::class.java)
        waitForApp()
    }

    /**
     * Waits for a file that a background thread writes after the activity is gone. The repository
     * renames a finished temporary file into place, so a file that exists is complete.
     */
    private fun waitForFile(file: File, timeoutMillis: Long = 15_000) {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
        while (!file.isFile) {
            if (System.nanoTime() > deadline) throw AssertionError("Timed out waiting for ${file.name} to be written")
            shadowOf(Looper.getMainLooper()).idleFor(20, TimeUnit.MILLISECONDS)
            Thread.sleep(10)
        }
    }

    /**
     * `preferencesDataStore` keeps one DataStore per process in a static field, which outlives a
     * Robolectric test. It is closed and cleared so the next activity opens the file afresh.
     */
    private fun forgetSettingsDataStore() {
        val holder = Class.forName("com.toytao.dice.data.SettingsRepositoryKt")
        val delegateField = holder.declaredFields.first { it.name.startsWith("settingsDataStore") }
        delegateField.isAccessible = true
        val delegate = delegateField.get(null)!!
        val scopeField = delegate.javaClass.getDeclaredField("scope").apply { isAccessible = true }
        val scope = scopeField.get(delegate) as CoroutineScope
        val job = scope.coroutineContext[Job]
        scope.cancel()
        // The file is released when the scope has finished.
        runBlocking { job?.join() }
        delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(delegate, null)
        scopeField.set(delegate, CoroutineScope(Dispatchers.IO + SupervisorJob()))
    }

    /**
     * The framework's view model factory is a static singleton that remembers the Application it
     * was first given. Robolectric makes a new Application for each test, so without this the
     * next test's view model would read the files of this test.
     */
    private fun forgetViewModelFactory() {
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        factory.declaredFields.first { it.name == "_instance" }.apply { isAccessible = true }.set(null, null)
    }

    // ---- Roll screen --------------------------------------------------------------------

    /** The big button at the bottom, whatever it currently says. */
    fun rollButton(): SemanticsNodeInteraction = compose.onNode(
        hasClickAction() and !isSelectable() and
            (hasText(str(R.string.action_roll)) or hasText(str(R.string.action_roll_again, 0).substringBefore("0"), substring = true)),
    )

    fun addDie(type: DieType, times: Int = 1) {
        val button = compose.onNodeWithContentDescription(str(R.string.cd_add_die, dieName(type)))
        button.performScrollTo()
        repeat(times) { button.performClick() }
        compose.waitForIdle()
    }

    fun removeDie(type: DieType, times: Int = 1) {
        val button = compose.onNodeWithContentDescription(str(R.string.cd_remove_die, dieName(type)))
        button.performScrollTo()
        repeat(times) { button.performClick() }
        compose.waitForIdle()
    }

    /** The pool written as notation above the dice counters (not the text field). */
    fun poolNotation(text: String): SemanticsNodeInteraction =
        compose.onNode(hasText(shown(text)) and !hasSetTextAction())

    /** Notation as it is displayed: with the invisible break opportunities the app puts in. */
    fun shown(notation: String): String = wrappableNotation(notation)

    fun notationField(): SemanticsNodeInteraction =
        compose.onNode(hasSetTextAction() and hasText(str(R.string.notation_label)))

    fun typeNotation(text: String) {
        notationField().performScrollTo()
        notationField().performTextReplacement(text)
        compose.waitForIdle()
    }

    /** Presses the roll button and waits until the dice have settled and the total is shown. */
    fun roll() {
        rollButton().performClick()
        awaitResult()
    }

    fun awaitResult() {
        advance(1_500)
        waitFor("the roll to finish") { !exists(hasContentDescription(str(R.string.roll_in_progress))) }
    }

    private val diePattern by lazy {
        // cd_die_result is "%1$s ได้ %2$s" / "%1$s shows %2$s".
        val marker = str(R.string.cd_die_result, "\u0000", "\u0001")
        val middle = marker.substringAfter("\u0000").substringBefore("\u0001")
        Regex("^(.+)" + Regex.escape(middle) + "(.+)$")
    }

    private fun isTrayDie(node: SemanticsNode): Boolean {
        val description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: return false
        return diePattern.matches(description)
    }

    private val trayDieMatcher = SemanticsMatcher("is a rolled die") { isTrayDie(it) }

    /** The dice on the table (roll screen) or in the list (history), in order. */
    fun shownDice(): List<ShownDie> = compose.onAllNodes(trayDieMatcher).fetchSemanticsNodes().map { node ->
        val description = node.config[SemanticsProperties.ContentDescription].first()
        val match = diePattern.matchEntire(description)!!
        val state = node.config.getOrNull(SemanticsProperties.StateDescription)
        ShownDie(
            name = match.groupValues[1],
            face = match.groupValues[2],
            locked = state == str(R.string.state_locked),
            dropped = state == str(R.string.state_dropped),
        )
    }

    fun trayDie(index: Int): SemanticsNodeInteraction = compose.onAllNodes(trayDieMatcher)[index]

    /** What a face is worth: heads 1, tails 0, plus 1, minus −1, blank 0, otherwise the number. */
    fun faceValue(face: String): Int = when (face) {
        str(R.string.coin_heads), str(R.string.fudge_plus) -> 1
        str(R.string.coin_tails), str(R.string.fudge_blank) -> 0
        str(R.string.fudge_minus) -> -1
        else -> face.toInt()
    }

    fun signed(value: Int): String = if (value < 0) "\u2212${-value}" else value.toString()

    /** Asserts that the big number equals the dice on the table plus [modifier]. */
    fun assertTotalMatchesDice(modifier: Int = 0): Int {
        val dice = shownDice()
        check(dice.isNotEmpty()) { "No dice on the table" }
        val total = dice.filter { !it.dropped }.sumOf { faceValue(it.face) } + modifier
        compose.onNode(hasContentDescription(str(R.string.cd_total, signed(total))) and hasText(signed(total)))
            .assertExists()
        return total
    }

    /** The rule verdict above the dice. It is a live region without a content description. */
    private val bannerMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion) and
        !SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)

    fun outcomeBanner(): SemanticsNodeInteraction = compose.onNode(bannerMatcher)

    fun hasOutcomeBanner(): Boolean = exists(bannerMatcher)

    fun bannerTexts(): List<String> =
        outcomeBanner().fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }

    // ---- Lists and dialogs --------------------------------------------------------------

    /** Scrolls the lazy list of the games or history screen until [matcher] is composed. */
    fun scrollListTo(matcher: SemanticsMatcher) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
        compose.waitForIdle()
    }

    fun inDialog(matcher: SemanticsMatcher): SemanticsNodeInteraction =
        compose.onNode(matcher and hasAnyAncestor(isDialog()))

    fun dialogButton(@StringRes label: Int): SemanticsNodeInteraction =
        inDialog(hasClickAction() and hasText(str(label)))

    fun dialogField(): SemanticsNodeInteraction = inDialog(hasSetTextAction())
}
