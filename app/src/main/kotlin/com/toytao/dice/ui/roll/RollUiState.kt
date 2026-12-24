package com.toytao.dice.ui.roll

import com.toytao.dice.core.DicePool
import com.toytao.dice.core.GameEvaluator
import com.toytao.dice.core.GameOutcome
import com.toytao.dice.core.GamePreset
import com.toytao.dice.core.ParseError
import com.toytao.dice.core.RollResult

/** What the big roll button does next. */
enum class RollAction { ROLL, REROLL_UNLOCKED }

/** Everything the roll screen shows. Immutable; changed only through [RollReducer]. */
data class RollUiState(
    /** The dice the next roll will use. */
    val pool: DicePool = DicePool.EMPTY,
    /** Why the notation field could not be parsed, or null when it is fine. */
    val notationError: ParseError? = null,
    /** The dice currently on the table, or null before the first roll. */
    val result: RollResult? = null,
    /** Incremented on every roll so the tray knows when to play the tumble animation. */
    val rollSerial: Int = 0,
    /** True while the tumble animation runs; the total is hidden meanwhile. */
    val isRolling: Boolean = false,
    /** The built-in game whose rule is applied to each result, if any. */
    val activeGame: GamePreset? = null,
    /** Expected total of [pool]; null when unknown or still being computed. */
    val expected: Double? = null,
    /** Luck of [result] as a 0.0..1.0 percentile; null when unknown. */
    val luck: Double? = null,
) {
    val canRoll: Boolean get() = !pool.isEmpty && !isRolling

    /** True when [result] was rolled from the pool that is still selected. */
    val resultMatchesPool: Boolean get() = result != null && result.pool == pool

    /** The rule outcome for [result], or null when no game is active or the roll does not fit. */
    val outcome: GameOutcome?
        get() {
            val game = activeGame ?: return null
            val current = result ?: return null
            return GameEvaluator.evaluate(game, current)
        }

    /** Rolls left in a multi-roll game (poker dice), or null when rolls are not limited. */
    val rollsLeft: Int?
        get() {
            val game = activeGame ?: return null
            if (game.maxRolls <= 1) return null
            val current = result ?: return game.maxRolls
            if (!resultMatchesPool) return game.maxRolls
            return (game.maxRolls - current.rollNumber).coerceAtLeast(0)
        }

    /** True when the current round of a multi-roll game still has rerolls left. */
    val isHoldRound: Boolean
        get() {
            val game = activeGame ?: return false
            val left = rollsLeft ?: return false
            return game.allowsHold && result != null && resultMatchesPool && left > 0
        }

    /**
     * Dice may be locked in free play and during a hold round, never in single-roll games.
     * A lone die cannot be locked: there would be nothing left to reroll.
     */
    val canLock: Boolean
        get() = when {
            result == null || isRolling || !resultMatchesPool -> false
            activeGame == null -> result.dice.size > 1
            else -> isHoldRound
        }

    val primaryAction: RollAction
        get() = if (isHoldRound) RollAction.REROLL_UNLOCKED else RollAction.ROLL

    /** In free play a separate "reroll the rest" button appears once some dice are locked. */
    val showRerollUnlocked: Boolean
        get() {
            val current = result ?: return false
            return activeGame == null && resultMatchesPool && !isRolling &&
                current.lockedCount in 1 until current.dice.size
        }
}
