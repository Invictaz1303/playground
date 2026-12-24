package com.toytao.dice.ui.roll

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.toytao.dice.AppViewModel
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.core.RollResult
import com.toytao.dice.data.AppSettings
import com.toytao.dice.feedback.ShakeToRollEffect
import com.toytao.dice.ui.components.DiePalette
import com.toytao.dice.ui.components.ScreenTitle
import com.toytao.dice.ui.components.TextInputDialog
import com.toytao.dice.ui.components.toPalette
import com.toytao.dice.ui.games.GameInfo

private enum class RollDialog { NONE, CUSTOM_DIE, SAVE_PRESET }

/**
 * The main screen: pick dice, roll them, read the result. Narrow windows stack everything in one
 * scrolling column with the roll button pinned below; wide windows put the table on the left
 * and the controls on the right. [onRollButtonsHeightChanged] reports the height in pixels of the
 * pinned button area, so the caller can keep snackbars clear of it.
 */
@Composable
fun RollScreen(
    state: RollUiState,
    settings: AppSettings,
    viewModel: AppViewModel,
    contentPadding: PaddingValues,
    onRollButtonsHeightChanged: (Int) -> Unit = {},
) {
    var dialog by rememberSaveable { mutableStateOf(RollDialog.NONE) }
    val palette = settings.diceColor.toPalette()
    // Lives here, not in the app shell, so a shake cannot roll behind an open dialog.
    ShakeToRollEffect(
        enabled = settings.shakeToRoll && dialog == RollDialog.NONE,
        onShake = viewModel::roll,
    )
    val tableScroll = rememberTableScroll(state.result)
    val fade = MaterialTheme.colorScheme.background

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        val twoPane = maxWidth >= 600.dp && maxWidth > maxHeight
        if (twoPane) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(tableScroll)
                            .padding(bottom = SCROLL_END_SPACE),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Header(state, viewModel, onSavePreset = { dialog = RollDialog.SAVE_PRESET })
                        Table(state, settings, palette, viewModel)
                    }
                    RollButtons(
                        state = state,
                        viewModel = viewModel,
                        compact = true,
                        modifier = Modifier
                            .onSizeChanged { onRollButtonsHeightChanged(it.height) }
                            .fadeAbove(fade)
                            .padding(top = 8.dp),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        // Level with the title on the left, not with the top edge.
                        .padding(start = 8.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Controls(state, palette, viewModel, onAddCustom = { dialog = RollDialog.CUSTOM_DIE })
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(tableScroll)
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = SCROLL_END_SPACE),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Header(state, viewModel, onSavePreset = { dialog = RollDialog.SAVE_PRESET })
                    Table(state, settings, palette, viewModel)
                    Controls(state, palette, viewModel, onAddCustom = { dialog = RollDialog.CUSTOM_DIE })
                }
                RollButtons(
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier
                        .onSizeChanged { onRollButtonsHeightChanged(it.height) }
                        .fadeAbove(fade)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }

    when (dialog) {
        RollDialog.CUSTOM_DIE -> TextInputDialog(
            title = stringResource(R.string.dialog_custom_die_title),
            label = stringResource(R.string.dialog_custom_die_label),
            confirmLabel = stringResource(R.string.action_add),
            supportingText = stringResource(
                R.string.dialog_custom_die_help,
                DieType.MIN_CUSTOM_SIDES,
                DieType.MAX_CUSTOM_SIDES,
            ),
            keyboardType = KeyboardType.Number,
            maxLength = 4,
            validate = { input -> input.trim().toIntOrNull()?.let(DieType::ofSides) },
            onConfirm = { type ->
                viewModel.addDie(type)
                dialog = RollDialog.NONE
            },
            onDismiss = { dialog = RollDialog.NONE },
        )
        RollDialog.SAVE_PRESET -> TextInputDialog(
            title = stringResource(R.string.dialog_save_preset_title),
            label = stringResource(R.string.dialog_save_preset_label),
            confirmLabel = stringResource(R.string.action_save),
            supportingText = wrappableNotation(state.pool.toNotation()),
            maxLength = AppViewModel.MAX_PRESET_NAME_LENGTH,
            validate = { input -> input.trim().takeIf { it.isNotEmpty() } },
            onConfirm = { name ->
                viewModel.saveCurrentPoolAsPreset(name)
                dialog = RollDialog.NONE
            },
            onDismiss = { dialog = RollDialog.NONE },
        )
        RollDialog.NONE -> Unit
    }
}

/** Room below the last control, so it clears the fade above the pinned roll button. */
private val SCROLL_END_SPACE = 20.dp
private val FADE_HEIGHT = 16.dp

/**
 * Lets the scrolling content fade out just above the pinned roll button instead of being cut off
 * mid-glyph, which looked like a clipping bug.
 */
private fun Modifier.fadeAbove(color: Color): Modifier = drawBehind {
    val height = FADE_HEIGHT.toPx()
    drawRect(
        brush = Brush.verticalGradient(listOf(color.copy(alpha = 0f), color), startY = -height, endY = 0f),
        topLeft = Offset(0f, -height),
        size = Size(size.width, height),
    )
}

/**
 * The scroll position of the column that holds the table. Every new roll brings the top (the
 * total) back into view, wherever the user had scrolled to pick the dice. Rolls are told apart
 * by their own data, so nothing scrolls when the screen is merely shown again.
 */
@Composable
private fun rememberTableScroll(result: RollResult?): ScrollState {
    val scroll = rememberScrollState()
    val rollKey = if (result == null) "" else "${result.timestamp}_${result.rollNumber}"
    var seenKey by rememberSaveable { mutableStateOf(rollKey) }
    LaunchedEffect(rollKey) {
        if (rollKey != seenKey) {
            seenKey = rollKey
            if (rollKey.isNotEmpty()) scroll.animateScrollTo(0)
        }
    }
    return scroll
}

@Composable
private fun Header(state: RollUiState, viewModel: AppViewModel, onSavePreset: () -> Unit) {
    val game = state.activeGame
    Column {
        ScreenTitle(
            text = stringResource(if (game != null) GameInfo.titleRes(game.rule) else R.string.roll_title),
        ) {
            if (game != null) {
                IconButton(onClick = viewModel::exitGame) {
                    Icon(
                        Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(R.string.action_exit_game),
                    )
                }
            }
            IconButton(onClick = onSavePreset, enabled = !state.pool.isEmpty) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = stringResource(R.string.action_save_preset))
            }
            IconButton(
                onClick = viewModel::clearPool,
                enabled = !state.pool.isEmpty || state.result != null,
            ) {
                // Not a bin: nothing saved is deleted, the table is only reset (and can be undone).
                Icon(Icons.Filled.RestartAlt, contentDescription = stringResource(R.string.action_clear))
            }
        }
        if (game != null) {
            Text(
                text = stringResource(GameInfo.descriptionRes(game.rule)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Table(state: RollUiState, settings: AppSettings, palette: DiePalette, viewModel: AppViewModel) {
    ResultPanel(
        state = state,
        speed = settings.animationSpeed,
        palette = palette,
        shakeEnabled = settings.shakeToRoll,
        onToggleLock = viewModel::toggleLock,
    )
}

@Composable
private fun Controls(
    state: RollUiState,
    palette: DiePalette,
    viewModel: AppViewModel,
    onAddCustom: () -> Unit,
) {
    PoolSummary(pool = state.pool, expected = state.expected)
    // Right under the pool it edits, where the empty table's hint ("or type a formula") points.
    NotationField(
        pool = state.pool,
        error = state.notationError,
        onNotationChanged = viewModel::onNotationChanged,
    )
    DicePicker(
        pool = state.pool,
        palette = palette,
        onAdd = viewModel::addDie,
        onRemove = viewModel::removeDie,
        onAddCustom = onAddCustom,
    )
    ModifierStepper(modifierValue = state.pool.modifier, onChange = viewModel::changeModifier)
}

/** The big roll button plus the context-dependent secondary action. */
@Composable
private fun RollButtons(
    state: RollUiState,
    viewModel: AppViewModel,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val rollsLeft = state.rollsLeft
    val label = if (state.primaryAction == RollAction.REROLL_UNLOCKED && rollsLeft != null) {
        stringResource(R.string.action_roll_again, rollsLeft)
    } else {
        stringResource(R.string.action_roll)
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            state.showRerollUnlocked -> OutlinedButton(
                onClick = viewModel::rerollUnlocked,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_reroll_unlocked))
            }
            state.isHoldRound -> OutlinedButton(
                onClick = viewModel::newRound,
                enabled = state.canRoll,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_new_round))
            }
        }
        Button(
            onClick = viewModel::roll,
            enabled = state.canRoll,
            modifier = Modifier
                .fillMaxWidth()
                // Landscape has little height to spare for the table.
                .heightIn(min = if (compact) 52.dp else 64.dp),
        ) {
            Icon(Icons.Filled.Casino, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(text = label, style = MaterialTheme.typography.titleLarge)
        }
    }
}
