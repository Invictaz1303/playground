package th.lotto.core

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RandomPickerTest {
    private class Fixed(private val value: (Int) -> Int) : Random() {
        override fun nextInt(bound: Int): Int = value(bound)
    }

    @Test
    fun formatAndRange() {
        val picker = RandomPicker(Random(42))
        for (kind in PickKind.entries) {
            repeat(3000) {
                val n = picker.pick(kind)
                assertEquals(kind.digits, n.length)
                assertTrue(n.all { it in '0'..'9' })
            }
        }
    }

    @Test
    fun leadingZerosAreKept() {
        val low = RandomPicker(Fixed { 7 })
        assertEquals("000007", low.pick(PickKind.SIX))
        assertEquals("007", low.pick(PickKind.THREE))
        assertEquals("07", low.pick(PickKind.TWO))
        val zero = RandomPicker(Fixed { 0 })
        assertEquals("000000", zero.pick(PickKind.SIX))
        assertEquals("00", zero.pick(PickKind.TWO))
        val top = RandomPicker(Fixed { it - 1 })
        assertEquals("999999", top.pick(PickKind.SIX))
        assertEquals("999", top.pick(PickKind.THREE))
        assertEquals("99", top.pick(PickKind.TWO))
    }

    @Test
    fun usesTheWholeSpace() {
        val bounds = ArrayList<Int>()
        val picker = RandomPicker(Fixed { bounds.add(it); 0 })
        PickKind.entries.forEach { picker.pick(it) }
        assertEquals(listOf(1_000_000, 1_000, 100), bounds)
        // seeded run: numbers starting with 0 do appear, and both halves of the range are hit
        val seeded = RandomPicker(Random(7))
        val picks = List(5000) { seeded.pick(PickKind.SIX) }
        assertTrue(picks.any { it.startsWith("0") })
        assertTrue(picks.any { it.startsWith("9") })
        val two = List(5000) { seeded.pick(PickKind.TWO) }.toSet()
        assertEquals(100, two.size)
    }

    @Test
    fun pickManyDistinct() {
        val picker = RandomPicker(Random(1))
        val six = picker.pickMany(PickKind.SIX, 50)
        assertEquals(50, six.size)
        assertEquals(50, six.toSet().size)
        assertTrue(six.all { it.length == 6 })
        // sparse path and dense path
        assertEquals(40, picker.pickMany(PickKind.TWO, 40).toSet().size)
        val dense = picker.pickMany(PickKind.THREE, 600)
        assertEquals(600, dense.size)
        assertEquals(600, dense.toSet().size)
        assertTrue(dense.all { it.length == 3 })
        // capped at the size of the space
        val all = picker.pickMany(PickKind.TWO, 150)
        assertEquals(100, all.size)
        assertEquals((0..99).map { it.toString().padStart(2, '0') }.toSet(), all.toSet())
    }

    @Test
    fun pickManyNonDistinctAndEmpty() {
        val picker = RandomPicker(Random(3))
        val many = picker.pickMany(PickKind.TWO, 500, distinct = false)
        assertEquals(500, many.size)
        assertTrue(many.toSet().size <= 100)
        assertTrue(picker.pickMany(PickKind.SIX, 0).isEmpty())
        assertTrue(picker.pickMany(PickKind.SIX, -5).isEmpty())
        assertTrue(picker.pickMany(PickKind.SIX, -5, distinct = false).isEmpty())
    }

    @Test
    fun defaultConstructorUsesSecureRandom() {
        val n = RandomPicker().pick(PickKind.SIX)
        assertTrue(PrizeChecker.isValidTicketNumber(n))
        assertEquals(5, RandomPicker().pickMany(PickKind.THREE, 5).size)
    }

    @Test
    fun roughlyUniform() {
        val picker = RandomPicker(Random(99))
        val counts = IntArray(100)
        repeat(100_000) { counts[picker.pick(PickKind.TWO).toInt()]++ }
        // expected 1000 each, sd ~31.5
        assertTrue(counts.all { it in 850..1150 })
    }

    @Test
    fun labels() {
        assertEquals(listOf(6, 3, 2), PickKind.entries.map { it.digits })
        assertEquals(RandomPick(PickKind.TWO, "07", 0), RandomPick(PickKind.TWO, "07"))
    }
}
