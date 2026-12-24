package com.toytao.dice.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.core.RollResult

/** Display name of a die type: "D6", "D100", or the localized name of the coin / fudge die. */
@Composable
fun dieName(type: DieType): String = when (type) {
    DieType.Coin -> stringResource(R.string.die_name_coin)
    DieType.Fudge -> stringResource(R.string.die_name_fudge)
    else -> type.notation.uppercase()
}

/** Spoken name of a face: the number, heads / tails, or plus / blank / minus. */
@Composable
fun faceName(type: DieType, value: Int): String = when (type) {
    DieType.Coin -> stringResource(
        if (value == DieType.Coin.HEADS) R.string.coin_heads else R.string.coin_tails,
    )
    DieType.Fudge -> stringResource(
        when {
            value > 0 -> R.string.fudge_plus
            value < 0 -> R.string.fudge_minus
            else -> R.string.fudge_blank
        },
    )
    else -> value.toString()
}

/** Accessibility description of a rolled die, e.g. "D6 ได้ 4". */
@Composable
fun dieResultDescription(type: DieType, value: Int): String =
    stringResource(R.string.cd_die_result, dieName(type), faceName(type, value))

/**
 * True when [this] is nothing but coins, so its total (heads count as 1) means little to a
 * player and the result is better put in words.
 */
val RollResult.isCoinsOnly: Boolean
    get() = modifier == 0 && dice.isNotEmpty() && dice.all { it.type == DieType.Coin && !it.dropped }

/** A coin-only result in words: "หัว" / "ก้อย" for one coin, "หัว 2 · ก้อย 1" for several. */
@Composable
fun coinSummary(result: RollResult): String {
    val heads = result.dice.count { it.value == DieType.Coin.HEADS }
    return if (result.dice.size == 1) {
        stringResource(if (heads == 1) R.string.outcome_coin_heads else R.string.outcome_coin_tails)
    } else {
        stringResource(R.string.outcome_coin_count, heads, result.dice.size - heads)
    }
}
