package com.toytao.dice.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DiceRollerTest {
    private val mixed = NotationParser.parseOrNull("5d6+2d20+3dF+2dC+1d100+2d7+4")!!

    @Test
    fun seededRollsAreDeterministic() {
        val a = DiceRoller(Random(42)).roll(mixed, 1L)
        val b = DiceRoller(Random(42)).roll(mixed, 1L)
        val c = DiceRoller(Random(43)).roll(mixed, 1L)
        assertEquals(a, b)
        assertNotEquals(a.values, c.values)
        // rerolls are deterministic too
        val r1 = DiceRoller(Random(7)).reroll(a.toggleLock(0), 2L)
        val r2 = DiceRoller(Random(7)).reroll(a.toggleLock(0), 2L)
        assertEquals(r1, r2)
    }

    @Test
    fun valuesStayInBoundsAndCoverAllFaces() {
        val roller = DiceRoller(Random(2024))
        val types = DieType.standard + DieType.Custom(2) + DieType.Custom(7)
        for (type in types) {
            val seen = HashSet<Int>()
            repeat(5000) {
                val v = roller.rollDie(type)
                assertTrue(type.isValidValue(v), "$v out of range for ${type.id}")
                seen.add(v)
            }
            assertEquals(type.faces.toSet(), seen, "all faces of ${type.id} should appear")
        }
        val big = DiceRoller(Random(5))
        repeat(2000) { assertTrue(big.rollDie(DieType.Custom(1000)) in 1..1000) }
    }

    @Test
    fun rollShapeAndTotal() {
        val roller = DiceRoller(Random(1))
        repeat(200) {
            val r = roller.roll(mixed, 99L)
            assertEquals(mixed, r.pool)
            assertEquals(mixed.totalDice, r.dice.size)
            assertEquals(4, r.modifier)
            assertEquals(99L, r.timestamp)
            assertEquals(1, r.rollNumber)
            assertEquals(r.dice.sumOf { it.value } + 4, r.total)
            assertEquals(r.total - 4, r.diceTotal)
            assertTrue(r.total in mixed.minTotal..mixed.maxTotal)
            assertTrue(r.dice.none { it.locked || it.dropped })
            // dice are ordered by group
            mixed.groups.forEachIndexed { gi, g ->
                val dice = r.diceOfGroup(gi)
                assertEquals(g.count, dice.size)
                assertTrue(dice.all { it.type == g.type })
            }
        }
        assertEquals(0..4, roller.roll(mixed, 0).groupRange(0))
        assertEquals(5..6, roller.roll(mixed, 0).groupRange(1))
    }

    @Test
    fun emptyPool() {
        val r = DiceRoller(Random(1)).roll(DicePool(modifier = 3), 0L)
        assertTrue(r.dice.isEmpty())
        assertEquals(3, r.total)
    }

    @Test
    fun defaultRollerUsesSecureRandomAndStaysInBounds() {
        val roller = DiceRoller()
        val pool = DicePool.of(DieType.D6, 40)
        repeat(50) {
            val r = roller.roll(pool, 0L)
            assertTrue(r.dice.all { it.value in 1..6 })
        }
    }

    @Test
    fun rerollOnlyChangesUnlockedDice() {
        val roller = DiceRoller(Random(11))
        val pool = DicePool.of(DieType.Custom(1000), 10)
        val first = roller.roll(pool, 1L).toggleLock(2).toggleLock(7)
        assertEquals(2, first.lockedCount)
        val second = roller.reroll(first, 2L)
        assertEquals(2, second.rollNumber)
        assertEquals(2L, second.timestamp)
        assertEquals(first.dice[2], second.dice[2])
        assertEquals(first.dice[7], second.dice[7])
        assertTrue(second.dice[2].locked && second.dice[7].locked)
        val changed = (0 until 10).count { first.dice[it].value != second.dice[it].value }
        assertTrue(changed >= 6, "unlocked d1000s should almost surely change")
        assertEquals(second.dice.sumOf { it.value }, second.total)

        val third = roller.reroll(second, 3L, keepLocked = false)
        assertEquals(3, third.rollNumber)
        assertEquals(0, third.lockedCount)
        assertNotEquals(second.dice[2].value to second.dice[7].value, third.dice[2].value to third.dice[7].value)
    }

    @Test
    fun lockHelpers() {
        val r = DiceRoller(Random(3)).roll(DicePool.of(DieType.D6, 3), 0L)
        assertTrue(r.toggleLock(1).dice[1].locked)
        assertFalse(r.toggleLock(1).toggleLock(1).dice[1].locked)
        assertEquals(r, r.toggleLock(9))
        assertEquals(r, r.withLock(-1, true))
        assertEquals(r, r.toggleLock(0).toggleLock(2).unlockAll())
        assertEquals("3d6", r.notation)
    }

    @Test
    fun keepHighestAndLowestAreHonoured() {
        val roller = DiceRoller(Random(77))
        val adv = NotationParser.parseOrNull("2d20kh1+3")!!
        val dis = NotationParser.parseOrNull("2d20kl1")!!
        val stat = NotationParser.parseOrNull("4d6kh3")!!
        repeat(500) {
            val a = roller.roll(adv, 0L)
            assertEquals(1, a.dice.count { it.dropped })
            assertEquals(a.values.max() + 3, a.total)
            assertEquals(1, a.keptDice.size)

            val d = roller.roll(dis, 0L)
            assertEquals(1, d.dice.count { it.dropped })
            assertEquals(d.values.min(), d.total)

            val s = roller.roll(stat, 0L)
            assertEquals(1, s.dice.count { it.dropped })
            assertEquals(s.values.sum() - s.values.min(), s.total)
        }
    }

    @Test
    fun keepTiesDropTheLaterDieAndMixedGroupsAreIndependent() {
        val pool = NotationParser.parseOrNull("2d20kh1+2d6")!!
        val dice = listOf(
            DieResult(DieType.D20, 9), DieResult(DieType.D20, 9),
            DieResult(DieType.D6, 1), DieResult(DieType.D6, 6),
        )
        val out = DiceRoller.applyKeep(pool, dice)
        assertEquals(listOf(false, true, false, false), out.map { it.dropped })
        // stale flags are recomputed
        val stale = dice.map { it.copy(dropped = true) }
        assertEquals(out, DiceRoller.applyKeep(pool, stale))
    }

    @Test
    fun rerollRecomputesDroppedDice() {
        val roller = DiceRoller(Random(5))
        val pool = NotationParser.parseOrNull("3d20kh1")!!
        var r = roller.roll(pool, 0L)
        repeat(200) {
            r = roller.reroll(r.unlockAll().withLock(0, true), 0L)
            assertEquals(2, r.dice.count { it.dropped })
            assertEquals(r.values.max(), r.total)
        }
    }
}
