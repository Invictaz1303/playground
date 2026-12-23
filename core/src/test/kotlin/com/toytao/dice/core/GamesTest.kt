package com.toytao.dice.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GamesTest {
    private fun fixed(preset: GamePreset, vararg values: Int, rollNumber: Int = 1): RollResult {
        val types = preset.pool.groups.flatMap { g -> List(g.count) { g.type } }
        require(types.size == values.size)
        val dice = DiceRoller.applyKeep(preset.pool, types.mapIndexed { i, t -> DieResult(t, values[i]) })
        val total = dice.filter { !it.dropped }.sumOf { it.value } + preset.pool.modifier
        return RollResult(preset.pool, dice, preset.pool.modifier, total, 0L, rollNumber)
    }

    @Test
    fun presetsAreConsistent() {
        assertEquals(GameRule.entries.toSet(), GamePresets.all.map { it.rule }.toSet())
        assertEquals(GamePresets.all.size, GamePresets.all.map { it.id }.distinct().size)
        assertEquals("3d6", GamePresets.HI_LO.pool.toNotation())
        assertEquals("2d6", GamePresets.TWO_DICE.pool.toNotation())
        assertEquals("1d20", GamePresets.D20_CHECK.pool.toNotation())
        assertEquals("2d20kh1", GamePresets.D20_ADVANTAGE.pool.toNotation())
        assertEquals("2d20kl1", GamePresets.D20_DISADVANTAGE.pool.toNotation())
        assertEquals("5d6", GamePresets.POKER_DICE.pool.toNotation())
        assertEquals(3, GamePresets.POKER_DICE.maxRolls)
        assertTrue(GamePresets.POKER_DICE.allowsHold)
        assertEquals("1dC", GamePresets.COIN_FLIP.pool.toNotation())
        assertEquals("1d100", GamePresets.PERCENTILE.pool.toNotation())
        assertEquals("4dF", GamePresets.FUDGE.pool.toNotation())
        assertEquals(GamePresets.FUDGE, GamePresets.byId("fudge"))
        assertNull(GamePresets.byId("x"))
        assertEquals(GamePresets.HI_LO, GamePresets.byRule(GameRule.HI_LO))
        // every preset evaluates its own random rolls
        val roller = DiceRoller(Random(1))
        for (p in GamePresets.all) repeat(50) { assertNotNull(GameEvaluator.evaluate(p, roller.roll(p.pool, 0L)), p.id) }
    }

    @Test
    fun hiLoBandsForEveryCombination() {
        for (a in 1..6) for (b in 1..6) for (c in 1..6) {
            val o = GameEvaluator.evaluate(GameRule.HI_LO, fixed(GamePresets.HI_LO, a, b, c)) as GameOutcome.HiLo
            val sum = a + b + c
            assertEquals(sum, o.sum)
            val expected = when {
                sum <= 10 -> HiLoBand.LOW
                sum == 11 -> HiLoBand.HILO
                else -> HiLoBand.HIGH
            }
            assertEquals(expected, o.band)
            assertEquals(a == b && b == c, o.isTriple)
            assertEquals(if (a == b && b == c) a else null, o.tripleValue)
            assertEquals(a == b || b == c || a == c, o.pairValue != null)
            assertEquals(listOf(a, b, c), o.faces)
        }
    }

    @Test
    fun hiLoSpecificCases() {
        fun hl(a: Int, b: Int, c: Int) = GameEvaluator.evaluate(GameRule.HI_LO, fixed(GamePresets.HI_LO, a, b, c)) as GameOutcome.HiLo
        assertEquals(HiLoBand.LOW, hl(1, 1, 2).band)
        assertEquals(HiLoBand.LOW, hl(4, 3, 3).band)
        assertEquals(HiLoBand.HILO, hl(6, 4, 1).band)
        assertEquals(HiLoBand.HIGH, hl(6, 5, 1).band)
        assertTrue(hl(1, 1, 1).isTriple); assertEquals(HiLoBand.LOW, hl(1, 1, 1).band)
        assertTrue(hl(6, 6, 6).isTriple); assertEquals(HiLoBand.HIGH, hl(6, 6, 6).band)
        assertEquals(4, hl(4, 4, 4).tripleValue)
        assertEquals(5, hl(5, 2, 5).pairValue)
        assertFalse(hl(5, 2, 5).isTriple)
    }

    @Test
    fun twoDice() {
        val d = GameEvaluator.evaluate(GameRule.TWO_DICE, fixed(GamePresets.TWO_DICE, 4, 4)) as GameOutcome.TwoDice
        assertEquals(GameOutcome.TwoDice(4, 4, 8, true), d)
        val n = GameEvaluator.evaluate(GameRule.TWO_DICE, fixed(GamePresets.TWO_DICE, 3, 4)) as GameOutcome.TwoDice
        assertEquals(GameOutcome.TwoDice(3, 4, 7, false), n)
    }

    @Test
    fun d20Checks() {
        fun check(v: Int) = GameEvaluator.evaluate(GameRule.D20_CHECK, fixed(GamePresets.D20_CHECK, v)) as GameOutcome.D20Check
        assertEquals(D20Kind.CRITICAL, check(20).kind)
        assertEquals(D20Kind.FUMBLE, check(1).kind)
        assertEquals(D20Kind.NORMAL, check(19).kind)
        assertEquals(D20Mode.NORMAL, check(5).mode)
        assertNull(check(5).discarded)

        val withMod = GamePresets.D20_CHECK.copy(pool = GamePresets.D20_CHECK.pool.withModifier(5))
        val m = GameEvaluator.evaluate(withMod, fixed(withMod, 20)) as GameOutcome.D20Check
        assertEquals(20, m.natural); assertEquals(25, m.total); assertEquals(D20Kind.CRITICAL, m.kind)

        val adv = GameEvaluator.evaluate(GameRule.D20_ADVANTAGE, fixed(GamePresets.D20_ADVANTAGE, 1, 20)) as GameOutcome.D20Check
        assertEquals(GameOutcome.D20Check(20, 20, D20Kind.CRITICAL, D20Mode.ADVANTAGE, 1), adv)
        val dis = GameEvaluator.evaluate(GameRule.D20_DISADVANTAGE, fixed(GamePresets.D20_DISADVANTAGE, 1, 20)) as GameOutcome.D20Check
        assertEquals(GameOutcome.D20Check(1, 1, D20Kind.FUMBLE, D20Mode.DISADVANTAGE, 20), dis)
        val tie = GameEvaluator.evaluate(GameRule.D20_ADVANTAGE, fixed(GamePresets.D20_ADVANTAGE, 7, 7)) as GameOutcome.D20Check
        assertEquals(7, tie.natural); assertEquals(7, tie.discarded); assertEquals(D20Kind.NORMAL, tie.kind)
    }

    @Test
    fun pokerHands() {
        fun h(vararg v: Int) = PokerDice.classify(v.toList())
        assertEquals(PokerHand.FIVE_OF_A_KIND, h(3, 3, 3, 3, 3))
        assertEquals(PokerHand.FOUR_OF_A_KIND, h(3, 3, 6, 3, 3))
        assertEquals(PokerHand.FULL_HOUSE, h(2, 5, 2, 5, 5))
        assertEquals(PokerHand.LARGE_STRAIGHT, h(5, 1, 3, 2, 4))
        assertEquals(PokerHand.LARGE_STRAIGHT, h(6, 5, 4, 3, 2))
        assertEquals(PokerHand.SMALL_STRAIGHT, h(1, 2, 3, 4, 6))
        assertEquals(PokerHand.SMALL_STRAIGHT, h(3, 4, 5, 6, 1))
        assertEquals(PokerHand.SMALL_STRAIGHT, h(2, 3, 4, 5, 5))
        assertEquals(PokerHand.THREE_OF_A_KIND, h(4, 4, 4, 1, 6))
        assertEquals(PokerHand.TWO_PAIR, h(1, 1, 6, 6, 3))
        assertEquals(PokerHand.PAIR, h(1, 1, 3, 5, 6))
        assertEquals(PokerHand.NOTHING, h(1, 2, 3, 5, 6))
        assertEquals(PokerHand.NOTHING, h(1, 2, 4, 5, 6))
        assertTrue(PokerHand.FIVE_OF_A_KIND > PokerHand.FOUR_OF_A_KIND)
        assertTrue(PokerHand.FULL_HOUSE > PokerHand.LARGE_STRAIGHT)
        assertTrue(PokerHand.PAIR > PokerHand.NOTHING)
    }

    @Test
    fun pokerHandCountsOverAllRolls() {
        val counts = HashMap<PokerHand, Int>()
        for (n in 0 until 7776) {
            var x = n
            val v = List(5) { val f = x % 6 + 1; x /= 6; f }
            counts.merge(PokerDice.classify(v), 1, Int::plus)
        }
        assertEquals(7776, counts.values.sum())
        assertEquals(6, counts[PokerHand.FIVE_OF_A_KIND])
        assertEquals(150, counts[PokerHand.FOUR_OF_A_KIND])
        assertEquals(300, counts[PokerHand.FULL_HOUSE])
        assertEquals(240, counts[PokerHand.LARGE_STRAIGHT])
        assertEquals(1200, counts[PokerHand.THREE_OF_A_KIND])
        assertEquals(1800, counts[PokerHand.TWO_PAIR])
    }

    @Test
    fun pokerTurnFlowWithHolds() {
        val roller = DiceRoller(Random(8))
        var r = roller.roll(GamePresets.POKER_DICE.pool, 0L)
        var o = GameEvaluator.evaluate(GamePresets.POKER_DICE, r) as GameOutcome.Poker
        assertEquals(1, o.rollNumber); assertEquals(2, o.rollsLeft); assertTrue(PokerDice.canReroll(r))
        r = roller.reroll(r.toggleLock(0).toggleLock(1), 1L)
        o = GameEvaluator.evaluate(GamePresets.POKER_DICE, r) as GameOutcome.Poker
        assertEquals(2, o.rollNumber); assertEquals(1, o.rollsLeft)
        r = roller.reroll(r, 2L)
        o = GameEvaluator.evaluate(GamePresets.POKER_DICE, r) as GameOutcome.Poker
        assertEquals(3, o.rollNumber); assertEquals(0, o.rollsLeft); assertFalse(PokerDice.canReroll(r))
        assertEquals(r.values.sorted(), o.sortedValues)
        assertEquals(PokerDice.classify(r.values), o.hand)
    }

    @Test
    fun coinPercentileFudge() {
        assertEquals(GameOutcome.CoinFlip(true, 1, 0), GameEvaluator.evaluate(GameRule.COIN_FLIP, fixed(GamePresets.COIN_FLIP, 1)))
        assertEquals(GameOutcome.CoinFlip(false, 0, 1), GameEvaluator.evaluate(GameRule.COIN_FLIP, fixed(GamePresets.COIN_FLIP, 0)))
        val three = GamePresets.COIN_FLIP.copy(pool = DicePool.of(DieType.Coin, 3))
        assertEquals(GameOutcome.CoinFlip(false, 2, 1), GameEvaluator.evaluate(three, fixed(three, 0, 1, 1)))
        assertEquals(GameOutcome.Percentile(100), GameEvaluator.evaluate(GameRule.PERCENTILE, fixed(GamePresets.PERCENTILE, 100)))
        assertEquals(
            GameOutcome.Fudge(total = 1, plus = 2, blank = 1, minus = 1),
            GameEvaluator.evaluate(GameRule.FUDGE, fixed(GamePresets.FUDGE, 1, -1, 0, 1)),
        )
    }

    @Test
    fun mismatchedShapesGiveNull() {
        val d20 = fixed(GamePresets.D20_CHECK, 10)
        assertNull(GameEvaluator.evaluate(GameRule.HI_LO, d20))
        assertNull(GameEvaluator.evaluate(GameRule.TWO_DICE, d20))
        assertNull(GameEvaluator.evaluate(GameRule.POKER_DICE, d20))
        assertNull(GameEvaluator.evaluate(GameRule.COIN_FLIP, d20))
        assertNull(GameEvaluator.evaluate(GameRule.PERCENTILE, d20))
        assertNull(GameEvaluator.evaluate(GameRule.FUDGE, d20))
        assertNull(GameEvaluator.evaluate(GameRule.D20_ADVANTAGE, d20))
        assertNull(GameEvaluator.evaluate(GameRule.D20_CHECK, fixed(GamePresets.HI_LO, 1, 2, 3)))
        assertNull(GameEvaluator.evaluate(GameRule.HI_LO, fixed(GamePresets.TWO_DICE, 1, 2)))
    }
}
