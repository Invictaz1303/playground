package com.toytao.dice.ui.roll

import com.toytao.dice.core.DicePool
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GamePreset
import com.toytao.dice.core.NotationParser
import com.toytao.dice.core.ParseResult
import com.toytao.dice.core.RollResult

/** Pure state transitions for the roll screen. No Android, no I/O, no randomness. */
object RollReducer {

    /**
     * Replaces the pool. A game stays active only while the dice still match its preset
     * (the modifier may change freely, e.g. "d20 + 5").
     */
    fun withPool(state: RollUiState, pool: DicePool): RollUiState {
        if (pool == state.pool) return state.copy(notationError = null)
        val game = state.activeGame?.takeIf { it.pool.groups == pool.groups }
        return state.copy(
            pool = pool,
            notationError = null,
            activeGame = game,
            expected = null,
        )
    }

    fun addDie(state: RollUiState, type: DieType, amount: Int = 1): RollUiState =
        withPool(state, state.pool.add(type, amount))

    fun removeDie(state: RollUiState, type: DieType, amount: Int = 1): RollUiState =
        withPool(state, state.pool.remove(type, amount))

    fun changeModifier(state: RollUiState, delta: Int): RollUiState =
        withPool(state, state.pool.withModifier(state.pool.modifier + delta))

    /** Applies text typed into the notation field: blank clears the pool, errors keep it. */
    fun applyNotation(state: RollUiState, text: String): RollUiState {
        if (text.isBlank()) return withPool(state, DicePool.EMPTY)
        return when (val parsed = NotationParser.parse(text)) {
            is ParseResult.Ok -> withPool(state, parsed.pool)
            is ParseResult.Error -> state.copy(notationError = parsed.reason)
        }
    }

    /** Starts a built-in game: its dice replace the pool and the table is cleared. */
    fun selectGame(state: RollUiState, game: GamePreset): RollUiState =
        state.copy(
            pool = game.pool,
            notationError = null,
            result = null,
            isRolling = false,
            activeGame = game,
            expected = null,
            luck = null,
        )

    /** Loads a saved pool in free play. */
    fun loadPool(state: RollUiState, pool: DicePool): RollUiState =
        state.copy(
            pool = pool,
            notationError = null,
            result = null,
            isRolling = false,
            activeGame = null,
            expected = null,
            luck = null,
        )

    /**
     * Brings back the dice of the previous session. [game] is resumed only while [pool] still
     * holds its dice (the modifier may differ); otherwise the pool is loaded in free play.
     */
    fun restoreSession(state: RollUiState, pool: DicePool, game: GamePreset?): RollUiState =
        if (game != null && game.pool.groups == pool.groups) {
            selectGame(state, game).copy(pool = pool)
        } else {
            loadPool(state, pool)
        }

    /** Leaves the active game but keeps its dice. */
    fun exitGame(state: RollUiState): RollUiState = state.copy(activeGame = null)

    /** Empties the pool and the table. */
    fun clear(state: RollUiState): RollUiState = loadPool(state, DicePool.EMPTY)

    /**
     * Takes back a [clear]: [before] returns, settled, as long as the table is still empty.
     * Once new dice were picked the old ones stay gone, so an undo never overwrites new work.
     */
    fun undoClear(state: RollUiState, before: RollUiState): RollUiState {
        if (!state.pool.isEmpty || state.result != null) return state
        return before.copy(
            notationError = null,
            // The serial only ever grows, so the tray never mistakes this for an old roll.
            rollSerial = state.rollSerial,
            isRolling = false,
        )
    }

    fun toggleLock(state: RollUiState, index: Int): RollUiState {
        val result = state.result ?: return state
        if (!state.canLock) return state
        return state.copy(result = result.toggleLock(index))
    }

    /** Puts freshly rolled dice on the table. */
    fun applyRoll(state: RollUiState, result: RollResult, animate: Boolean): RollUiState =
        state.copy(
            result = result,
            rollSerial = state.rollSerial + 1,
            isRolling = animate,
            luck = null,
        )

    /** Marks the tumble animation of [result] as finished. */
    fun finishRoll(state: RollUiState, result: RollResult, luck: Double?): RollUiState {
        val current = state.result ?: return state
        if (current.timestamp != result.timestamp || current.rollNumber != result.rollNumber) return state
        return state.copy(isRolling = false, luck = luck)
    }
}
