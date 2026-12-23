package com.toytao.dice.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotationParserTest {
    private fun ok(s: String): DicePool {
        val r = NotationParser.parse(s)
        assertTrue(r is ParseResult.Ok, "expected Ok for '$s' but was $r")
        return r.pool
    }

    private fun err(s: String): ParseError {
        val r = NotationParser.parse(s)
        assertTrue(r is ParseResult.Error, "expected Error for '$s' but was $r")
        assertTrue(r.position in 0..s.length, "position ${r.position} out of bounds for '$s'")
        return r.reason
    }

    @Test
    fun simple() {
        assertEquals(DicePool.of(DieType.D6, 3), ok("3d6"))
        assertEquals(DicePool.of(DieType.D20, 1, 5), ok("1d20+5"))
        assertEquals(DicePool.of(DieType.D20, 1), ok("d20"))
        assertEquals(DicePool.of(DieType.D100, 1), ok("d%"))
        assertEquals(DicePool.of(DieType.D100, 2), ok("2d100"))
        assertEquals(DicePool.of(DieType.Fudge, 4), ok("4dF"))
        assertEquals(DicePool.of(DieType.Coin, 3), ok("3dc"))
        assertEquals(DicePool.of(DieType.Custom(7), 2), ok("2d7"))
        assertEquals(DicePool.of(DieType.Custom(2), 1), ok("d2"))
        assertEquals(DicePool.of(DieType.Custom(1000), 1), ok("d1000"))
    }

    @Test
    fun compound() {
        assertEquals(
            DicePool(listOf(DiceGroup(DieType.D6, 2), DiceGroup(DieType.D20, 1)), -3),
            ok("2d6+1d20-3"),
        )
        assertEquals(DicePool(listOf(DiceGroup(DieType.D6, 1)), 2), ok("5+d6-3"))
        assertEquals(DicePool(listOf(DiceGroup(DieType.D6, 1)), -2), ok("-2+1d6"))
        assertEquals(DicePool(listOf(DiceGroup(DieType.D6, 1)), 3), ok("+d6+1+2"))
        assertEquals(DicePool.of(DieType.D6, 3), ok("1d6+2d6"))
        assertEquals(DicePool.of(DieType.D6, 40), ok("40d6"))
        assertEquals(40, ok("20d6+20d8").totalDice)
    }

    @Test
    fun keep() {
        assertEquals(DicePool.of(DieType.D20, 2, keep = Keep(KeepMode.HIGHEST, 1)), ok("2d20kh1"))
        assertEquals(DicePool.of(DieType.D20, 2, keep = Keep(KeepMode.LOWEST, 1)), ok("2d20kl1"))
        assertEquals(DicePool.of(DieType.D6, 4, keep = Keep(KeepMode.HIGHEST, 3)), ok("4d6k3"))
        assertEquals(DicePool.of(DieType.D20, 2, 5, Keep(KeepMode.HIGHEST, 1)), ok("2d20kh1+5"))
        // keep groups are not merged with plain groups of the same die
        assertEquals(
            listOf(DiceGroup(DieType.D20, 2, Keep(KeepMode.LOWEST, 1)), DiceGroup(DieType.D20, 1)),
            ok("2d20kl1+1d20").groups,
        )
    }

    @Test
    fun whitespaceAndCase() {
        assertEquals(ok("2d6+1d20-3"), ok("  2 D6 +  1d20\t- 3 "))
        assertEquals(ok("2d20kh1"), ok("2D20KH1"))
        assertEquals(ok("4dF"), ok("4df"))
        assertEquals(ok("d%"), ok(" D% "))
    }

    @Test
    fun errors() {
        assertEquals(ParseError.EMPTY, err(""))
        assertEquals(ParseError.EMPTY, err("   "))
        assertEquals(ParseError.TOO_LONG, err("1d6" + "+1".repeat(60)))
        assertEquals(ParseError.NO_DICE, err("5"))
        assertEquals(ParseError.NO_DICE, err("5+3"))
        for (bad in listOf("abc", "2d", "d", "2d6+", "2d6++1", "2x6", "2d6 3", "1 0d6", "2d2 0", "2d6k", "2d6kh", "2d6kx1", "+", "2d6d6",
            "2d6.5", "1d20+5a", "๒d6", "2d-6", "(2d6)")) {
            assertEquals(ParseError.SYNTAX, err(bad), bad)
        }
        assertEquals(ParseError.COUNT_OUT_OF_RANGE, err("0d6"))
        assertEquals(ParseError.COUNT_OUT_OF_RANGE, err("41d6"))
        assertEquals(ParseError.COUNT_OUT_OF_RANGE, err("99999999999999999999d6"))
        assertEquals(ParseError.TOO_MANY_DICE, err("20d6+21d8"))
        assertEquals(ParseError.TOO_MANY_DICE, err("40d6+1d6"))
        assertEquals(ParseError.SIDES_OUT_OF_RANGE, err("1d1"))
        assertEquals(ParseError.SIDES_OUT_OF_RANGE, err("1d0"))
        assertEquals(ParseError.SIDES_OUT_OF_RANGE, err("1d1001"))
        assertEquals(ParseError.SIDES_OUT_OF_RANGE, err("1d99999999999999999999"))
        assertEquals(ParseError.KEEP_OUT_OF_RANGE, err("2d20kh0"))
        assertEquals(ParseError.KEEP_OUT_OF_RANGE, err("2d20kh3"))
        assertEquals(ParseError.KEEP_OUT_OF_RANGE, err("2d20kl99999999999"))
        assertEquals(ParseError.MODIFIER_OUT_OF_RANGE, err("1d6+10000"))
        assertEquals(ParseError.MODIFIER_OUT_OF_RANGE, err("1d6-10000"))
        assertEquals(ParseError.MODIFIER_OUT_OF_RANGE, err("1d6+99999999999999999999"))
        assertEquals(ParseError.NEGATIVE_DICE, err("2d6-1d4"))
        assertEquals(ParseError.NEGATIVE_DICE, err("-d6"))
        assertNull(NotationParser.parseOrNull("nope"))
    }

    @Test
    fun boundsAccepted() {
        assertEquals(9999, ok("1d6+9999").modifier)
        assertEquals(-9999, ok("1d6-9999").modifier)
        assertEquals(0, ok("1d6+5000+5000-10000").modifier)
        assertEquals(2, ok("2d6kh2").groups[0].keep!!.count)
    }

    @Test
    fun errorPosition() {
        val r = NotationParser.parse("2d6+1d1001") as ParseResult.Error
        assertEquals(ParseError.SIDES_OUT_OF_RANGE, r.reason)
        assertEquals(6, r.position)
        val s = NotationParser.parse("2d6 x") as ParseResult.Error
        assertEquals(4, s.position)
        assertEquals(8, (NotationParser.parse(" 2 d6 + x") as ParseResult.Error).position)
        assertEquals(4, (NotationParser.parse("2d6 3") as ParseResult.Error).position)
    }

    @Test
    fun roundTripsRandomPools() {
        val rnd = kotlin.random.Random(9)
        val types = DieType.standard + DieType.Custom(3) + DieType.Custom(999)
        repeat(300) {
            var pool = DicePool().withModifier(rnd.nextInt(-50, 51))
            for (t in types.shuffled(rnd).take(rnd.nextInt(1, 5))) {
                pool = pool.add(t, rnd.nextInt(1, 8))
                if (rnd.nextInt(4) == 0) {
                    val mode = if (rnd.nextBoolean()) KeepMode.HIGHEST else KeepMode.LOWEST
                    pool = pool.setKeep(t, Keep(mode, rnd.nextInt(1, pool.countOf(t) + 1)))
                }
            }
            assertEquals(pool, ok(pool.toNotation()), pool.toNotation())
        }
    }
}
