package com.toytao.dice.ui.roll

import com.toytao.dice.core.RollResult

/**
 * Builds the arithmetic shown under the total, e.g. "4 + 2 + 6 − 3 = 9". The spaces around the
 * modifier and the equals sign are non-breaking, so a wrapped line never ends in "=".
 */
object Breakdown {
    /** Above this many kept dice the individual values are summarised as their sum. */
    const val MAX_LISTED_DICE = 12

    private const val MINUS = "\u2212"
    private const val NBSP = "\u00A0"

    /**
     * Returns null when the breakdown would only repeat the total (a single die, or more dice
     * than are listed, without a modifier).
     * Dropped dice are left out; negative faces are parenthesised.
     */
    fun build(result: RollResult): String? {
        val kept = result.keptDice
        if (kept.size <= 1 && result.modifier == 0) return null
        // Too many dice to list and nothing to add: "134 = 134" would say nothing.
        if (kept.size > MAX_LISTED_DICE && result.modifier == 0) return null
        return buildString {
            if (kept.size > MAX_LISTED_DICE) {
                append(signed(result.diceTotal, parenthesise = false))
            } else {
                append(kept.joinToString(" + ") { signed(it.value, parenthesise = true) })
            }
            if (result.modifier > 0) append(" +").append(NBSP).append(result.modifier)
            if (result.modifier < 0) append(" ").append(MINUS).append(NBSP).append(-result.modifier)
            // The last term, the equals sign and the total never part when the line wraps.
            append(NBSP).append("=").append(NBSP).append(signed(result.total, parenthesise = false))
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

/**
 * [notation] prepared for display. A long pool such as "1d4+3d6+1d8+1d100" has no spaces, so a
 * narrow screen would break it anywhere, even inside a number ("1d10" / "0"). An invisible
 * zero-width space before every sign lets it wrap between the terms instead.
 */
fun wrappableNotation(notation: String): String = buildString(notation.length + 8) {
    notation.forEachIndexed { index, char ->
        if (index > 0 && (char == '+' || char == '-')) append(ZERO_WIDTH_SPACE)
        append(char)
    }
}

private const val ZERO_WIDTH_SPACE = '\u200B'
