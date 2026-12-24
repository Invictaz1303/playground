package com.toytao.dice.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GamePreset
import com.toytao.dice.core.GamePresets
import com.toytao.dice.data.SavedPreset
import com.toytao.dice.ui.components.ConfirmDialog
import com.toytao.dice.ui.components.DiePalette
import com.toytao.dice.ui.components.DieView
import com.toytao.dice.ui.components.ScreenTitle
import com.toytao.dice.ui.components.SectionHeader
import com.toytao.dice.ui.roll.wrappableNotation

/** Built-in games and the user's saved pools. Picking one loads it into the roll screen. */
@Composable
fun GamesScreen(
    presets: List<SavedPreset>,
    activeGameId: String?,
    palette: DiePalette,
    onSelectGame: (GamePreset) -> Unit,
    onSelectPreset: (SavedPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "title") { ScreenTitle(stringResource(R.string.games_title)) }
        item(key = "builtin_header") { SectionHeader(stringResource(R.string.games_builtin_header)) }
        items(GamePresets.all, key = { "game_" + it.id }) { game ->
            val (iconType, iconValue) = GameInfo.icon(game.rule)
            PresetCard(
                title = stringResource(GameInfo.titleRes(game.rule)),
                description = stringResource(GameInfo.descriptionRes(game.rule)),
                notation = game.pool.toNotation(),
                iconType = iconType,
                iconValue = iconValue,
                palette = palette,
                selected = game.id == activeGameId,
                onClick = { onSelectGame(game) },
            )
        }
        item(key = "saved_header") {
            SectionHeader(
                text = stringResource(R.string.games_saved_header),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (presets.isEmpty()) {
            item(key = "saved_empty") {
                Text(
                    text = stringResource(R.string.games_saved_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(presets, key = { "preset_" + it.id }) { preset ->
            val firstType = preset.pool.groups.firstOrNull()?.type ?: DieType.D6
            PresetCard(
                title = preset.name,
                description = null,
                notation = preset.pool.toNotation(),
                iconType = firstType,
                iconValue = firstType.maxValue,
                palette = palette,
                selected = false,
                selectable = false,
                onClick = { onSelectPreset(preset) },
                trailing = {
                    IconButton(onClick = { pendingDeleteId = preset.id }) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.cd_delete_preset, preset.name),
                        )
                    }
                },
            )
        }
    }

    val deleteId = pendingDeleteId
    val deleteTarget = presets.firstOrNull { it.id == deleteId }
    if (deleteTarget != null) {
        ConfirmDialog(
            title = stringResource(R.string.dialog_delete_preset_title),
            message = stringResource(R.string.dialog_delete_preset_message, deleteTarget.name),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                onDeletePreset(deleteTarget.id)
                pendingDeleteId = null
            },
            onDismiss = { pendingDeleteId = null },
        )
    }
}

@Composable
private fun PresetCard(
    title: String,
    description: String?,
    notation: String,
    iconType: DieType,
    iconValue: Int,
    palette: DiePalette,
    selected: Boolean,
    onClick: () -> Unit,
    selectable: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            // Built-in games say which one is active; saved sets are plain buttons.
            .then(if (selectable) Modifier.semantics { this.selected = selected } else Modifier),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DieView(
                type = iconType,
                value = iconValue,
                palette = palette,
                size = 48.dp,
                modifier = Modifier.clearAndSetSemantics { },
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (description != null) {
                    Text(text = description, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    text = wrappableNotation(notation),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (trailing != null) trailing()
        }
    }
}
