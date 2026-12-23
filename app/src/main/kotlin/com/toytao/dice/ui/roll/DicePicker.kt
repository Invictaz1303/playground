package com.toytao.dice.ui.roll

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.toytao.dice.R
import com.toytao.dice.core.DicePool
import com.toytao.dice.core.DieType
import com.toytao.dice.ui.components.DiePalette
import com.toytao.dice.ui.components.DieView
import com.toytao.dice.ui.components.dieName

/**
 * One counter per die type, wrapped over as many rows as needed so every kind of die is visible
 * without scrolling sideways: the standard dice, any custom dice already in the pool, and a
 * button that adds a die with any number of sides.
 */
@Composable
fun DicePicker(
    pool: DicePool,
    palette: DiePalette,
    onAdd: (DieType) -> Unit,
    onRemove: (DieType) -> Unit,
    onAddCustom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val customTypes = pool.groups.map { it.type }.filter { !it.isStandard }.distinct()
    val canAdd = pool.canAdd(1)

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (type in DieType.standard + customTypes) {
            DieCounter(
                type = type,
                count = pool.countOf(type),
                canAdd = canAdd,
                palette = palette,
                onAdd = { onAdd(type) },
                onRemove = { onRemove(type) },
            )
        }
        CustomDieButton(enabled = canAdd, onClick = onAddCustom)
    }
}

@Composable
private fun DieCounter(
    type: DieType,
    count: Int,
    canAdd: Boolean,
    palette: DiePalette,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
) {
    val name = dieName(type)
    val summary = pluralStringResource(R.plurals.cd_die_in_pool, count, name, count)
    Column(
        modifier = Modifier
            .width(104.dp)
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clearAndSetSemantics { contentDescription = summary },
        ) {
            BadgedBox(
                badge = {
                    if (count > 0) {
                        Badge { Text(count.toString()) }
                    }
                },
            ) {
                DieView(type = type, value = type.maxValue, palette = palette, size = 48.dp)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedIconButton(onClick = onRemove, enabled = count > 0) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = stringResource(R.string.cd_remove_die, name),
                )
            }
            Spacer(Modifier.width(4.dp))
            FilledTonalIconButton(onClick = onAdd, enabled = canAdd) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_add_die, name),
                )
            }
        }
    }
}

@Composable
private fun CustomDieButton(enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.roll_custom_die)
    Column(
        modifier = Modifier
            .width(104.dp)
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = label },
        ) {
            Icon(imageVector = Icons.Filled.Add, contentDescription = null)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}
