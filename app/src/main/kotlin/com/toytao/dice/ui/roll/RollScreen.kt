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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.toytao.dice.AppViewModel
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.data.AppSettings
import com.toytao.dice.ui.components.DiePalette
import com.toytao.dice.ui.components.ScreenTitle
import com.toytao.dice.ui.components.TextInputDialog
import com.toytao.dice.ui.components.toPalette
import com.toytao.dice.ui.games.GameInfo

private enum class RollDialog { NONE, CUSTOM_DIE, SAVE_PRESET }

/**
 * The main screen: pick dice, roll them, read the result. Narrow windows stack everything in one
 * scrolling column with the roll button pinned below; wide windows put the table on the left
 * and the controls on the right.
 */
@Composable
fun RollScreen(
    state: RollUiState,
    settings: AppSettings,
    viewModel: AppViewModel,
    contentPadding: PaddingValues,
) {
    var dialog by rememberSaveable { mutableStateOf(RollDialog.NONE) }
    val palette = settings.diceColor.toPalette()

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
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Header(state, viewModel, onSavePreset = { dialog = RollDialog.SAVE_PRESET })
                        Table(state, settings, palette, viewModel)
                    }
                    RollButtons(state, viewModel, modifier = Modifier.padding(top = 8.dp))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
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
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Header(state, viewModel, onSavePreset = { dialog = RollDialog.SAVE_PRESET })
                    Table(state, settings, palette, viewModel)
                    Controls(state, palette, viewModel, onAddCustom = { dialog = RollDialog.CUSTOM_DIE })
                }
                RollButtons(
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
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
            supportingText = state.pool.toNotation(),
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

@Composable
private fun Header(state: RollUiState, viewModel: AppViewModel, onSavePreset: () -> Unit) {
    val game = state.activeGame
    Column {
        ScreenTitle(
            text = stringResource(if (game != null) GameInfo.titleRes(game.rule) else R.string.roll_title),
        ) {
            IconButton(onClick = onSavePreset, enabled = !state.pool.isEmpty) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = stringResource(R.string.action_save_preset))
            }
            IconButton(
                onClick = viewModel::clearPool,
                enabled = !state.pool.isEmpty || state.result != null,
            ) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_clear))
            }
        }
        if (game != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(GameInfo.descriptionRes(game.rule)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = viewModel::exitGame) {
                    Text(stringResource(R.string.action_exit_game))
                }
            }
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
    DicePicker(
        pool = state.pool,
        palette = palette,
        onAdd = viewModel::addDie,
        onRemove = viewModel::removeDie,
        onAddCustom = onAddCustom,
    )
    ModifierStepper(modifierValue = state.pool.modifier, onChange = viewModel::changeModifier)
    NotationField(
        pool = state.pool,
        error = state.notationError,
        onNotationChanged = viewModel::onNotationChanged,
    )
}

/** The big roll button plus the context-dependent secondary action. */
@Composable
private fun RollButtons(state: RollUiState, viewModel: AppViewModel, modifier: Modifier = Modifier) {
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
                .heightIn(min = 64.dp),
        ) {
            Icon(Icons.Filled.Casino, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(text = label, style = MaterialTheme.typography.titleLarge)
        }
    }
}
