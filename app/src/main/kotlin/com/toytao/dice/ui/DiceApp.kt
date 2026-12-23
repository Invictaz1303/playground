package com.toytao.dice.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.toytao.dice.AppViewModel
import com.toytao.dice.R
import com.toytao.dice.UiMessage
import com.toytao.dice.data.AppSettings
import com.toytao.dice.feedback.ShakeToRollEffect
import com.toytao.dice.ui.components.toPalette
import com.toytao.dice.ui.games.GamesScreen
import com.toytao.dice.ui.history.HistoryScreen
import com.toytao.dice.ui.roll.RollScreen
import com.toytao.dice.ui.settings.SettingsScreen
import kotlinx.coroutines.flow.collectLatest

/** The four top-level destinations. */
enum class AppTab(@param:StringRes val labelRes: Int, val icon: ImageVector) {
    ROLL(R.string.tab_roll, Icons.Filled.Casino),
    GAMES(R.string.tab_games, Icons.Filled.SportsEsports),
    HISTORY(R.string.tab_history, Icons.Filled.History),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings),
}

@StringRes
private fun messageRes(message: UiMessage): Int = when (message) {
    UiMessage.PRESET_SAVED -> R.string.message_preset_saved
    UiMessage.PRESET_DELETED -> R.string.message_preset_deleted
    UiMessage.HISTORY_CLEARED -> R.string.message_history_cleared
    UiMessage.DICE_LIMIT_REACHED -> R.string.message_dice_limit
}

/**
 * The app shell: a bottom bar in portrait, a navigation rail in landscape, and the selected
 * screen in between. Also hosts snackbars, shake-to-roll and the keep-screen-on flag.
 */
@Composable
fun DiceApp(viewModel: AppViewModel, settings: AppSettings) {
    var tab by rememberSaveable { mutableStateOf(AppTab.ROLL) }
    // Back returns to the roll table first; from there it leaves the app as usual.
    BackHandler(enabled = tab != AppTab.ROLL) { tab = AppTab.ROLL }
    val rollState by viewModel.roll.collectAsStateWithLifecycle()
    val historyState by viewModel.history.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val messageTexts by rememberUpdatedState(
        mapOf(
            UiMessage.PRESET_SAVED to stringResource(messageRes(UiMessage.PRESET_SAVED)),
            UiMessage.PRESET_DELETED to stringResource(messageRes(UiMessage.PRESET_DELETED)),
            UiMessage.HISTORY_CLEARED to stringResource(messageRes(UiMessage.HISTORY_CLEARED)),
            UiMessage.DICE_LIMIT_REACHED to stringResource(messageRes(UiMessage.DICE_LIMIT_REACHED)),
        ),
    )
    LaunchedEffect(viewModel) {
        // A new message replaces the one on screen: cancelling showSnackbar dismisses it.
        viewModel.messages.collectLatest { message ->
            val text = messageTexts[message] ?: return@collectLatest
            snackbarHostState.showSnackbar(text)
        }
    }

    ShakeToRollEffect(enabled = settings.shakeToRoll && tab == AppTab.ROLL, onShake = viewModel::roll)
    KeepScreenOn(settings.keepScreenOn)

    val useRail = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val palette = settings.diceColor.toPalette()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!useRail) {
                NavigationBar {
                    for (item in AppTab.entries) {
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            if (useRail) {
                NavigationRail(windowInsets = WindowInsets(0, 0, 0, 0)) {
                    for (item in AppTab.entries) {
                        NavigationRailItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.labelRes)) },
                        )
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                val noPadding = androidx.compose.foundation.layout.PaddingValues()
                when (tab) {
                    AppTab.ROLL -> RollScreen(rollState, settings, viewModel, noPadding)
                    AppTab.GAMES -> GamesScreen(
                        presets = presets,
                        activeGameId = rollState.activeGame?.id,
                        palette = palette,
                        onSelectGame = { game ->
                            viewModel.selectGame(game)
                            tab = AppTab.ROLL
                        },
                        onSelectPreset = { preset ->
                            viewModel.loadPreset(preset)
                            tab = AppTab.ROLL
                        },
                        onDeletePreset = viewModel::deletePreset,
                        contentPadding = noPadding,
                    )
                    AppTab.HISTORY -> HistoryScreen(
                        state = historyState,
                        palette = palette,
                        onClear = viewModel::clearHistory,
                        contentPadding = noPadding,
                    )
                    AppTab.SETTINGS -> SettingsScreen(settings, viewModel, noPadding)
                }
            }
        }
    }
}

/** Keeps the display awake while [enabled] and this composable is on screen. */
@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}
