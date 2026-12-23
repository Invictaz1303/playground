package com.toytao.dice

import com.toytao.dice.core.DicePool
import com.toytao.dice.core.DiceRandom
import com.toytao.dice.core.DiceRoller
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GamePresets
import com.toytao.dice.core.ParseError
import com.toytao.dice.data.AnimationSpeed
import com.toytao.dice.ui.roll.Breakdown
import com.toytao.dice.ui.roll.RollAction
import com.toytao.dice.ui.roll.RollReducer
import com.toytao.dice.ui.roll.RollTiming
import com.toytao.dice.ui.roll.RollUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RollReducerTest {
    private val roller = DiceRoller(DiceRandom.seeded(7))

    @Test
    fun addAndRemoveDiceUpdateThePool() {
        var state = RollUiState()
        state = RollReducer.addDie(state, DieType.D6)
        state = RollReducer.addDie(state, DieType.D6)
        state = RollReducer.addDie(state, DieType.D20)
        assertEquals("2d6+1d20", state.pool.toNotation())
        state = RollReducer.removeDie(state, DieType.D6)
        state = RollReducer.changeModifier(state, -3)
        assertEquals("1d6+1d20-3", state.pool.toNotation())
        assertTrue(state.canRoll)
    }

    @Test
    fun notationErrorsKeepThePoolAndValidTextClearsTheError() {
        var state = RollReducer.applyNotation(RollUiState(), "2d6+1")
        assertEquals("2d6+1", state.pool.toNotation())
        state = RollReducer.applyNotation(state, "2d6+")
        assertEquals(ParseError.SYNTAX, state.notationError)
        assertEquals("2d6+1", state.pool.toNotation())
        state = RollReducer.applyNotation(state, "3d8")
        assertNull(state.notationError)
        assertEquals("3d8", state.pool.toNotation())
        state = RollReducer.applyNotation(state, "   ")
        assertTrue(state.pool.isEmpty)
        assertFalse(state.canRoll)
    }

    @Test
    fun gameStaysActiveOnlyWhileItsDiceAreUnchanged() {
        var state = RollReducer.selectGame(RollUiState(), GamePresets.D20_CHECK)
        state = RollReducer.changeModifier(state, 5)
        assertEquals(GamePresets.D20_CHECK, state.activeGame)
        state = RollReducer.addDie(state, DieType.D4)
        assertNull(state.activeGame)
    }

    @Test
    fun restoredSessionResumesTheGameOnlyWhileItsDiceMatch() {
        val withModifier = GamePresets.D20_CHECK.pool.withModifier(5)
        var state = RollReducer.restoreSession(RollUiState(), withModifier, GamePresets.D20_CHECK)
        assertEquals(GamePresets.D20_CHECK, state.activeGame)
        assertEquals(withModifier, state.pool)

        state = RollReducer.restoreSession(RollUiState(), DicePool.of(DieType.D6, 2), GamePresets.D20_CHECK)
        assertNull(state.activeGame)
        assertEquals(DicePool.of(DieType.D6, 2), state.pool)

        state = RollReducer.restoreSession(RollUiState(), withModifier, null)
        assertNull(state.activeGame)
    }

    @Test
    fun aLoneDieCannotBeLockedInFreePlay() {
        var state = RollReducer.loadPool(RollUiState(), DicePool.of(DieType.D20, 1))
        state = RollReducer.applyRoll(state, roller.roll(state.pool, 1L), animate = false)
        assertFalse(state.canLock)
        assertEquals(state, RollReducer.toggleLock(state, 0))
    }

    @Test
    fun singleRollGamesDoNotAllowLocking() {
        var state = RollReducer.selectGame(RollUiState(), GamePresets.HI_LO)
        state = RollReducer.applyRoll(state, roller.roll(state.pool, 1L), animate = false)
        assertFalse(state.canLock)
        assertEquals(state, RollReducer.toggleLock(state, 0))
        assertNotNull(state.outcome)
    }

    @Test
    fun pokerDiceAllowsThreeRollsWithHeldDice() {
        var state = RollReducer.selectGame(RollUiState(), GamePresets.POKER_DICE)
        assertEquals(RollAction.ROLL, state.primaryAction)
        assertEquals(3, state.rollsLeft)

        var result = roller.roll(state.pool, 1L)
        state = RollReducer.applyRoll(state, result, animate = false)
        assertEquals(RollAction.REROLL_UNLOCKED, state.primaryAction)
        assertEquals(2, state.rollsLeft)
        assertTrue(state.canLock)

        state = RollReducer.toggleLock(state, 0)
        val held = state.result!!.dice[0].value
        result = roller.reroll(state.result!!, 2L)
        state = RollReducer.applyRoll(state, result, animate = false)
        assertEquals(held, state.result!!.dice[0].value)
        assertEquals(1, state.rollsLeft)

        result = roller.reroll(state.result!!, 3L)
        state = RollReducer.applyRoll(state, result, animate = false)
        assertEquals(0, state.rollsLeft)
        assertEquals(RollAction.ROLL, state.primaryAction)
        assertFalse(state.canLock)
    }

    @Test
    fun freePlayOffersRerollOnlyWhenSomeButNotAllDiceAreLocked() {
        var state = RollReducer.loadPool(RollUiState(), DicePool.of(DieType.D6, 2))
        state = RollReducer.applyRoll(state, roller.roll(state.pool, 1L), animate = true)
        assertTrue(state.isRolling)
        assertFalse(state.canLock)
        state = RollReducer.finishRoll(state, state.result!!, luck = 0.5)
        assertEquals(0.5, state.luck!!, 0.0)
        assertFalse(state.showRerollUnlocked)
        state = RollReducer.toggleLock(state, 0)
        assertTrue(state.showRerollUnlocked)
        state = RollReducer.toggleLock(state, 1)
        assertFalse(state.showRerollUnlocked)
    }

    @Test
    fun breakdownListsKeptDiceAndModifier() {
        val pool = DicePool.of(DieType.D6, 3, modifier = -2)
        val result = roller.roll(pool, 1L)
        val values = result.values
        assertEquals(
            "${values[0]} + ${values[1]} + ${values[2]} \u2212 2 = ${Breakdown.signed(result.total, false)}",
            Breakdown.build(result),
        )
        assertNull(Breakdown.build(roller.roll(DicePool.of(DieType.D20), 1L)))
    }

    @Test
    fun timingIsZeroWhenAnimationIsOffAndBoundedOtherwise() {
        assertEquals(0, RollTiming.totalMillis(AnimationSpeed.OFF, 10))
        assertEquals(750, RollTiming.totalMillis(AnimationSpeed.NORMAL, 1))
        assertTrue(RollTiming.totalMillis(AnimationSpeed.NORMAL, 40) <= 750 + 300)
        assertTrue(RollTiming.totalMillis(AnimationSpeed.FAST, 40) < RollTiming.totalMillis(AnimationSpeed.NORMAL, 40))
    }
}
