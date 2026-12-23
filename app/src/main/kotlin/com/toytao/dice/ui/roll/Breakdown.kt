package com.toytao.dice.ui.roll

import com.toytao.dice.core.RollResult

/** Builds the arithmetic shown under the total, e.g. "4 + 2 + 6 − 3 = 9". */
object Breakdown {
    /** Above this many kept dice the individual values are summarised as their sum. */
    const val MAX_LISTED_DICE = 12

    private const val MINUS = "\u2212"

    /**
     * Returns null when the breakdown would only repeat the total (a single die, no modifier).
     * Dropped dice are left out; negative faces are parenthesised.
     */
    fun build(result: RollResult): String? {
        val kept = result.keptDice
        if (kept.size <= 1 && result.modifier == 0) return null
        return buildString {
            if (kept.size > MAX_LISTED_DICE) {
                append(signed(result.diceTotal, parenthesise = false))
            } else {
                append(kept.joinToString(" + ") { signed(it.value, parenthesise = true) })
            }
            if (result.modifier > 0) append(" + ").append(result.modifier)
            if (result.modifier < 0) append(" ").append(MINUS).append(" ").append(-result.modifier)
            append(" = ").append(signed(result.total, parenthesise = false))
        }
    }

    /** The values of the dropped dice, in roll order. */
    fun dropped(result: RollResult): List<Int> = result.dice.filter { it.dropped }.map { it.value }

    /** [value] with a typographic minus sign. */
    fun signed(value: Int, parenthesise: Boolean): String = when {
        value >= 0 -> value.toString()
        parenthesise -> "($MINUS${-value})"
        else -> "$MINUS${-value}"
    }
}
