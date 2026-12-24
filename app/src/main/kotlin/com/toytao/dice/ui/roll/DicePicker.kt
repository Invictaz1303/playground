package com.toytao.dice.ui.roll

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.toytao.dice.R
import com.toytao.dice.core.DicePool
import com.toytao.dice.core.DieType
import com.toytao.dice.ui.components.DiePalette
import com.toytao.dice.ui.components.DieView
import com.toytao.dice.ui.components.dieName

/** The narrowest a counter can be: two 48dp buttons around a die and its name. */
private val MIN_TILE_WIDTH = 136.dp
private val TILE_GAP = 8.dp
private val PREVIEW_SIZE = 40.dp
private const val MAX_COLUMNS = 4

/**
 * One counter per die type in a grid that uses the whole width: two columns on a phone, more on
 * wider windows. Shown are the standard dice, any custom dice already in the pool, and a tile
 * that adds a die with any number of sides.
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

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = ((maxWidth + TILE_GAP) / (MIN_TILE_WIDTH + TILE_GAP)).toInt().coerceIn(1, MAX_COLUMNS)
        // Whole pixels, so rounding can never push the last tile of a row onto the next one.
        val tileWidth = with(LocalDensity.current) {
            ((constraints.maxWidth - TILE_GAP.roundToPx() * (columns - 1)) / columns).toDp()
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
            verticalArrangement = Arrangement.spacedBy(TILE_GAP),
            maxItemsInEachRow = columns,
        ) {
            for (type in DieType.standard + customTypes) {
                DieCounter(
                    type = type,
                    count = pool.countOf(type),
                    canAdd = canAdd,
                    palette = palette,
                    width = tileWidth,
                    onAdd = { onAdd(type) },
                    onRemove = { onRemove(type) },
                )
            }
            CustomDieTile(enabled = canAdd, palette = palette, width = tileWidth, onClick = onAddCustom)
        }
    }
}

/** Minus, the die with its name and how many are in the pool, plus. */
@Composable
private fun DieCounter(
    type: DieType,
    count: Int,
    canAdd: Boolean,
    palette: DiePalette,
    width: Dp,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
) {
    val name = dieName(type)
    val summary = pluralStringResource(R.plurals.cd_die_in_pool, count, name, count)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.width(width),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedIconButton(onClick = onRemove, enabled = count > 0) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = stringResource(R.string.cd_remove_die, name),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clearAndSetSemantics { contentDescription = summary },
            ) {
                BadgedBox(
                    badge = {
                        if (count > 0) {
                            Badge { Text(count.toString()) }
                        }
                    },
                ) {
                    PreviewDie(type = type, palette = palette)
                }
                // On the narrowest phones a name such as "บวก/ลบ" is a little wider than the gap
                // between the buttons. It may reach into their (empty) touch margins instead
                // of being cut short.
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.wrapContentWidth(unbounded = true),
                )
            }
            FilledTonalIconButton(onClick = onAdd, enabled = canAdd) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_add_die, name),
                )
            }
        }
    }
}

/**
 * The die as it looks in the picker: its highest face, except for the fudge die, whose highest
 * face is a plus sign that would read as one more "add" button.
 */
@Composable
private fun PreviewDie(type: DieType, palette: DiePalette) {
    if (type == DieType.Fudge) {
        MarkedDie(type = type, mark = "±", palette = palette)
    } else {
        DieView(type = type, value = type.maxValue, palette = palette, size = PREVIEW_SIZE)
    }
}

/** A blank die with [mark] written on it. */
@Composable
private fun MarkedDie(type: DieType, mark: String, palette: DiePalette) {
    Box(contentAlignment = Alignment.Center) {
        DieView(type = type, value = null, palette = palette, size = PREVIEW_SIZE)
        val fontSize = with(LocalDensity.current) { (PREVIEW_SIZE * 0.5f).toSp() }
        Text(
            text = mark,
            color = palette.ink,
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Opens the dialog that adds a die with any number of sides. */
@Composable
private fun CustomDieTile(enabled: Boolean, palette: DiePalette, width: Dp, onClick: () -> Unit) {
    val label = stringResource(R.string.roll_custom_die)
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .width(width)
            .semantics {
                contentDescription = label
                role = Role.Button
            },
    ) {
        Row(
            modifier = Modifier
                // As tall as the counters next to it.
                .heightIn(min = 68.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .alpha(if (enabled) 1f else 0.38f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            MarkedDie(type = DieType.Custom(CUSTOM_PREVIEW_SIDES), mark = "?", palette = palette)
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
    }
}

private const val CUSTOM_PREVIEW_SIDES = 30
