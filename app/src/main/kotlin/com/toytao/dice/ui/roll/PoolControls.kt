package com.toytao.dice.ui.roll

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.toytao.dice.R
import com.toytao.dice.core.DicePool
import com.toytao.dice.core.NotationParser
import com.toytao.dice.core.ParseError
import java.util.Locale

/** The selected pool as notation, with its size and its possible range. */
@Composable
fun PoolSummary(pool: DicePool, expected: Double?, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (pool.isEmpty) {
            Text(
                text = stringResource(R.string.pool_empty),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = pool.toNotation(),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = pluralStringResource(
                    R.plurals.pool_dice_count,
                    pool.totalDice,
                    pool.totalDice,
                    DicePool.MAX_DICE,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val range = stringResource(
                R.string.pool_range,
                Breakdown.signed(pool.minTotal, parenthesise = false),
                Breakdown.signed(pool.maxTotal, parenthesise = false),
            )
            val text = if (expected == null) {
                range
            } else {
                range + " · " + stringResource(R.string.pool_average, formatOneDecimal(expected))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A number with one decimal in the current locale's format, with a typographic minus. */
internal fun formatOneDecimal(value: Double): String =
    String.format(Locale.getDefault(), "%.1f", value).replace('-', '\u2212')

/** The constant added to (or subtracted from) every roll. */
@Composable
fun ModifierStepper(modifierValue: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shown = when {
        modifierValue > 0 -> "+$modifierValue"
        else -> Breakdown.signed(modifierValue, parenthesise = false)
    }
    val description = stringResource(R.string.cd_modifier_value, shown)
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.roll_modifier),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        FilledTonalIconButton(
            onClick = { onChange(-1) },
            enabled = modifierValue > -DicePool.MAX_MODIFIER,
        ) {
            Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.cd_modifier_decrease))
        }
        Text(
            text = shown,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(min = 72.dp)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = description
                },
        )
        FilledTonalIconButton(
            onClick = { onChange(1) },
            enabled = modifierValue < DicePool.MAX_MODIFIER,
        ) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_modifier_increase))
        }
    }
}

/**
 * Free-form dice notation, parsed on every keystroke. The text is kept locally so typing never
 * fights the state; it is rewritten only when the pool is changed from elsewhere.
 */
@Composable
fun NotationField(
    pool: DicePool,
    error: ParseError?,
    onNotationChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf(pool.toNotation()) }
    LaunchedEffect(pool, error) {
        if (error == null) {
            val typedPool = if (text.isBlank()) DicePool.EMPTY else NotationParser.parseOrNull(text)
            if (typedPool != pool) text = pool.toNotation()
        }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            val trimmed = input.take(NotationParser.MAX_LENGTH)
            text = trimmed
            onNotationChanged(trimmed)
        },
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.notation_label)) },
        placeholder = { Text(stringResource(R.string.notation_placeholder)) },
        supportingText = {
            Text(
                text = stringResource(
                    if (error != null && text.isNotBlank()) notationErrorRes(error) else R.string.notation_help,
                ),
            )
        },
        isError = error != null && text.isNotBlank(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
    )
}
