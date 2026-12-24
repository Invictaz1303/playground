package com.toytao.dice.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class DieTypeAndPoolTest {
    @Test
    fun standardDiceHaveExpectedRanges() {
        assertEquals(1..6, DieType.D6.faces)
        assertEquals(1..100, DieType.D100.faces)
        assertEquals(0..1, DieType.Coin.faces)
        assertEquals(-1..1, DieType.Fudge.faces)
        assertEquals(3, DieType.Fudge.sides)
        assertEquals(1..7, DieType.Custom(7).faces)
        assertEquals(9, DieType.standard.size)
        assertEquals(DieType.standard.size, DieType.standard.map { it.id }.distinct().size)
    }

    @Test
    fun labels() {
        assertEquals("5", DieType.D6.label(5))
        assertEquals("H", DieType.Coin.label(DieType.Coin.HEADS))
        assertEquals("T", DieType.Coin.label(DieType.Coin.TAILS))
        assertEquals(listOf("-", "0", "+"), DieType.Fudge.faces.map { DieType.Fudge.label(it) })
    }

    @Test
    fun customBounds() {
        assertFailsWith<IllegalArgumentException> { DieType.Custom(1) }
        assertFailsWith<IllegalArgumentException> { DieType.Custom(1001) }
        DieType.Custom(2); DieType.Custom(1000)
        assertNull(DieType.ofSides(1))
        assertNull(DieType.ofSides(1001))
        assertSame(DieType.D20, DieType.ofSides(20))
        assertEquals(DieType.Custom(7), DieType.ofSides(7))
        assertFalse(DieType.Custom(7).isStandard)
        assertTrue(DieType.D8.isStandard)
    }

    @Test
    fun idsRoundTrip() {
        for (t in DieType.standard + DieType.Custom(7) + DieType.Custom(6)) {
            assertEquals(t, DieType.fromId(t.id))
        }
        assertNull(DieType.fromId("nope"))
        assertNull(DieType.fromId("custom1"))
        assertNull(DieType.fromId("customx"))
    }

    @Test
    fun addRemoveSetCount() {
        var pool = DicePool().add(DieType.D6).add(DieType.D6, 2).add(DieType.D20)
        assertEquals(listOf(DiceGroup(DieType.D6, 3), DiceGroup(DieType.D20, 1)), pool.groups)
        assertEquals(4, pool.totalDice)
        pool = pool.remove(DieType.D6)
        assertEquals(2, pool.countOf(DieType.D6))
        pool = pool.remove(DieType.D20)
        assertEquals(listOf(DiceGroup(DieType.D6, 2)), pool.groups)
        pool = pool.remove(DieType.D6, 99)
        assertTrue(pool.isEmpty)
        assertEquals(pool, pool.remove(DieType.D6))
        pool = pool.setCount(DieType.D8, 5).setCount(DieType.D4, 2).setCount(DieType.D8, 1)
        assertEquals("1d8+2d4", pool.toNotation())
        assertEquals("2d4", pool.setCount(DieType.D8, 0).toNotation())
        assertEquals(pool, pool.setCount(DieType.D12, 0))
        assertEquals(pool, pool.add(DieType.D6, 0))
        assertEquals(pool, pool.add(DieType.D6, -3))
        assertEquals(DicePool.EMPTY, pool.withModifier(3).clear())
    }

    @Test
    fun maxDiceIsEnforced() {
        var pool = DicePool().add(DieType.D6, 39)
        assertTrue(pool.canAdd(1)); assertFalse(pool.canAdd(2))
        pool = pool.add(DieType.D8, 5)
        assertEquals(DicePool.MAX_DICE, pool.totalDice)
        assertEquals(1, pool.countOf(DieType.D8))
        assertEquals(pool, pool.add(DieType.D6))
        assertEquals(0, pool.remainingCapacity)
        assertEquals(39, pool.setCount(DieType.D6, 100).countOf(DieType.D6))
        assertFailsWith<IllegalArgumentException> { DiceGroup(DieType.D6, 41) }
        assertFailsWith<IllegalArgumentException> { DiceGroup(DieType.D6, 0) }
        assertFailsWith<IllegalArgumentException> {
            DicePool(listOf(DiceGroup(DieType.D6, 30), DiceGroup(DieType.D8, 11)))
        }
        assertFailsWith<IllegalArgumentException> { DicePool(modifier = 10_000) }
        assertEquals(9999, DicePool().withModifier(50_000).modifier)
        assertEquals(-9999, DicePool().withModifier(-50_000).modifier)
    }

    @Test
    fun keepRules() {
        assertFailsWith<IllegalArgumentException> { DiceGroup(DieType.D20, 2, Keep(KeepMode.HIGHEST, 3)) }
        assertFailsWith<IllegalArgumentException> { Keep(KeepMode.HIGHEST, 0) }
        var pool = DicePool.of(DieType.D6, 4).setKeep(DieType.D6, Keep(KeepMode.HIGHEST, 3))
        assertEquals("4d6kh3", pool.toNotation())
        assertEquals(3, pool.minTotal); assertEquals(18, pool.maxTotal)
        pool = pool.remove(DieType.D6, 2)
        assertEquals("2d6kh2", pool.toNotation())
        pool = pool.setKeep(DieType.D6, Keep(KeepMode.LOWEST, 9))
        assertEquals("2d6kl2", pool.toNotation())
        assertEquals("2d6", pool.setKeep(DieType.D6, null).toNotation())
        assertEquals("1d6kl1", pool.setCount(DieType.D6, 1).toNotation())
    }

    @Test
    fun notation() {
        val pool = DicePool(
            listOf(DiceGroup(DieType.D6, 2), DiceGroup(DieType.D20, 2, Keep(KeepMode.LOWEST, 1)),
                DiceGroup(DieType.Fudge, 4), DiceGroup(DieType.Coin, 1), DiceGroup(DieType.Custom(7), 3),
                DiceGroup(DieType.D100, 1)),
            -3,
        )
        assertEquals("2d6+2d20kl1+4dF+1dC+3d7+1d100-3", pool.toNotation())
        assertEquals(pool, NotationParser.parseOrNull(pool.toNotation()))
        assertEquals("", DicePool().toNotation())
        assertEquals("+2", DicePool(modifier = 2).toNotation())
        assertEquals("1d20+5", DicePool.of(DieType.D20, 1, 5).toNotation())
    }

    @Test
    fun jsonRoundTrip() {
        val pool = DicePool(
            listOf(DiceGroup(DieType.D20, 2, Keep(KeepMode.HIGHEST, 1)), DiceGroup(DieType.Custom(13), 2),
                DiceGroup(DieType.Coin, 1), DiceGroup(DieType.Fudge, 4)),
            4,
        )
        val json = Json.encodeToString(DicePool.serializer(), pool)
        assertTrue(json.contains("\"d20\"") && json.contains("\"custom13\""), json)
        assertEquals(pool, Json.decodeFromString(DicePool.serializer(), json))

        val result = DiceRoller(DiceRandom.seeded(1)).roll(pool, 123L).toggleLock(0)
        val text = Json.encodeToString(RollResult.serializer(), result)
        assertEquals(result, Json.decodeFromString(RollResult.serializer(), text))

        for (preset in GamePresets.all) {
            val s = Json.encodeToString(GamePreset.serializer(), preset)
            assertEquals(preset, Json.decodeFromString(GamePreset.serializer(), s))
        }
        assertFailsWith<kotlinx.serialization.SerializationException> {
            Json.decodeFromString(DieType.serializer(), "\"bogus\"")
        }
    }
}
