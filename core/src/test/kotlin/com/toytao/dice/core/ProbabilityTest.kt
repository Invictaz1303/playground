package com.toytao.dice.core

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProbabilityTest {
    private fun pool(s: String) = NotationParser.parseOrNull(s)!!
    private fun dist(s: String) = assertNotNull(Probability.distribution(pool(s)), s)
    private fun near(expected: Double, actual: Double, eps: Double = 1e-9) =
        assertTrue(abs(expected - actual) <= eps, "expected $expected but was $actual")

    /** Brute-force reference by full enumeration. */
    private fun brute(p: DicePool): Map<Int, Double> {
        val types = p.groups.flatMap { g -> List(g.count) { g.type } }
        val out = HashMap<Int, Double>()
        val values = IntArray(types.size)
        var combos = 0L
        fun rec(i: Int) {
            if (i == types.size) {
                val dice = DiceRoller.applyKeep(p, types.mapIndexed { k, t -> DieResult(t, values[k]) })
                val total = dice.filter { !it.dropped }.sumOf { it.value } + p.modifier
                out.merge(total, 1.0, Double::plus); combos++
                return
            }
            for (v in types[i].faces) { values[i] = v; rec(i + 1) }
        }
        rec(0)
        return out.mapValues { it.value / combos }
    }

    @Test
    fun sumsToOne() {
        for (s in listOf("1d6", "3d6", "2d6+1d20-3", "4dF", "5dC", "d%", "2d20kh1", "2d20kl1", "4d6kh3", "40d6",
            "10d100", "40d1000", "3d7+2d4kl1+2", "10d20kh3", "8d100kl2")) {
            val d = dist(s)
            near(1.0, d.toArray().sum(), 1e-9)
            assertTrue(d.toArray().all { it >= 0.0 }, s)
            assertEquals(pool(s).minTotal, d.min, s)
            assertEquals(pool(s).maxTotal, d.max, s)
            assertTrue(d.probabilityOf(d.min) > 0.0 && d.probabilityOf(d.max) > 0.0, s)
            assertEquals(0.0, d.probabilityOf(d.min - 1)); assertEquals(0.0, d.probabilityOf(d.max + 1))
        }
    }

    @Test
    fun knownValues() {
        val two = dist("2d6")
        near(1 / 36.0, two.probabilityOf(2)); near(6 / 36.0, two.probabilityOf(7)); near(1 / 36.0, two.probabilityOf(12))
        near(7.0, two.mean); assertEquals(7, two.mode)
        near(35.0 / 6, two.variance)
        near(21 / 36.0, two.probabilityAtMost(7)); near(21 / 36.0, two.probabilityAtLeast(7))
        near(0.5, two.luck(7)); near(1 - 1 / 72.0, two.luck(12)); near(1 / 72.0, two.luck(2))
        assertEquals(0.0, two.luck(1)); assertEquals(1.0, two.luck(13))

        val hilo = dist("3d6")
        near(0.5, hilo.probabilityAtMost(10)); near(27 / 216.0, hilo.probabilityOf(11)); near(81 / 216.0, hilo.probabilityAtLeast(12))

        val adv = dist("2d20kh1")
        near(39 / 400.0, adv.probabilityOf(20)); near(1 / 400.0, adv.probabilityOf(1)); near(13.825, adv.mean)
        val dis = dist("2d20kl1")
        near(39 / 400.0, dis.probabilityOf(1)); near(1 / 400.0, dis.probabilityOf(20)); near(7.175, dis.mean)
        near(12.244598765432098, dist("4d6kh3").mean, 1e-9)

        val fudge = dist("4dF")
        assertEquals(-4, fudge.min); assertEquals(4, fudge.max)
        near(19 / 81.0, fudge.probabilityOf(0)); near(0.0, fudge.mean)
        val coins = dist("3dC")
        near(3 / 8.0, coins.probabilityOf(2)); assertEquals(0, coins.min); assertEquals(3, coins.max)
        near(0.01, dist("d%+5").probabilityOf(105))
    }

    @Test
    fun matchesBruteForce() {
        for (s in listOf("2d6+1d4-2", "3d6kh2", "3d6kl2", "4d4kl1+1d6", "5d4kh3", "2dF+1dC+1d3", "3d5kh1+2d5kl1", "4d6kl3",
            "3d6kh3", "2d8kl1+2d8kh1+7")) {
            val p = pool(s)
            val expected = brute(p)
            val d = dist(s)
            for (t in d.min..d.max) near(expected[t] ?: 0.0, d.probabilityOf(t), 1e-12)
        }
    }

    @Test
    fun expectedMinMax() {
        assertEquals(3, Probability.min(pool("3d6"))); assertEquals(18, Probability.max(pool("3d6")))
        assertEquals(-1, Probability.min(pool("2d6-3"))); assertEquals(9, Probability.max(pool("2d6-3")))
        assertEquals(1, Probability.min(pool("2d20kh1"))); assertEquals(20, Probability.max(pool("2d20kh1")))
        near(10.5, Probability.expectedValue(pool("3d6"))!!)
        near(15.5, Probability.expectedValue(pool("1d20+5"))!!)
        near(0.0, Probability.expectedValue(pool("4dF"))!!)
        near(1.0, Probability.expectedValue(pool("2dC"))!!)
        near(13.825, Probability.expectedValue(pool("2d20kh1"))!!)
        near(20020.0, Probability.expectedValue(pool("40d1000"))!!)
        for (s in listOf("2d6+1d20-3", "40d6", "3d7+4dF")) near(dist(s).mean, Probability.expectedValue(pool(s))!!, 1e-6)
    }

    @Test
    fun emptyPoolAndLuck() {
        val d = assertNotNull(Probability.distribution(DicePool(modifier = 4)))
        assertEquals(4, d.min); assertEquals(4, d.max); near(1.0, d.probabilityOf(4)); near(0.5, d.luck(4))
        val r = DiceRoller(Random(3)).roll(pool("3d6"), 0L)
        near(dist("3d6").luck(r.total), Probability.luck(r)!!)
        near(0.5, Probability.luck(pool("2d6"), 7)!!)
        // luck is monotonic
        val big = dist("10d10")
        var prev = -1.0
        for (t in big.min..big.max) { val l = big.luck(t); assertTrue(l > prev); prev = l }
        assertEquals(big.max - big.min + 1, big.entries().size)
    }

    @Test
    fun tooLargeFallsBackToNull() {
        assertNull(Probability.distribution(pool("20d1000+20d999")))
        assertNull(Probability.distribution(pool("40d1000kh20")))
        assertNull(Probability.expectedValue(pool("40d1000kh20")))
        assertNull(Probability.luck(pool("40d1000kh20"), 5000))
        // but min/max and plain expected value still work
        assertEquals(20, Probability.min(pool("40d1000kh20")))
        assertNotNull(Probability.expectedValue(pool("20d1000+20d999")))
    }

    @Test
    fun largePoolIsFastAndSymmetric() {
        val start = System.nanoTime()
        val d = dist("40d1000")
        val p = d.toArray()
        for (i in 0 until p.size / 2) assertEquals(p[i], p[p.size - 1 - i])
        near(20020.0, d.mean, 1e-6)
        assertTrue((System.nanoTime() - start) / 1_000_000 < 5000)
    }

    @Test
    fun historyStats() {
        assertEquals(HistoryStats.EMPTY, HistoryStats.from(emptyList()))
        val p = pool("2d6+1")
        fun res(a: Int, b: Int) = RollResult(p, listOf(DieResult(DieType.D6, a), DieResult(DieType.D6, b)), 1, a + b + 1, 0L)
        val coin = RollResult(DicePool.of(DieType.Coin), listOf(DieResult(DieType.Coin, 1)), 0, 1, 0L)
        val stats = HistoryStats.from(listOf(res(1, 1), res(6, 6), res(3, 6), coin))
        assertEquals(4, stats.count)
        assertEquals(7, stats.totalDice)
        near((3 + 13 + 10 + 1) / 4.0, stats.averageTotal)
        assertEquals(1, stats.minTotal); assertEquals(13, stats.maxTotal)
        assertEquals(mapOf(1 to 2, 2 to 0, 3 to 1, 4 to 0, 5 to 0, 6 to 3), stats.faceFrequency[DieType.D6])
        assertEquals(mapOf(0 to 0, 1 to 1), stats.faceFrequency[DieType.Coin])
        assertEquals(6, stats.diceCount(DieType.D6)); assertEquals(0, stats.diceCount(DieType.D20))
        near(23 / 6.0, stats.averageFace(DieType.D6)!!)
        assertNull(stats.averageFace(DieType.D20)); assertNull(stats.mostFrequentFace(DieType.D20))
        assertEquals(6, stats.mostFrequentFace(DieType.D6))
        val d = dist("2d6+1")
        near((d.luck(3) + d.luck(13) + d.luck(10) + 0.75) / 4, stats.averageLuck!!)
        assertNull(HistoryStats.from(listOf(res(1, 1)), includeLuck = false).averageLuck)

        // dropped dice are counted in frequencies; a long seeded history converges
        val roller = DiceRoller(Random(123))
        val many = List(6000) { roller.roll(pool("1d6"), it.toLong()) }
        val s = HistoryStats.from(many)
        near(3.5, s.averageTotal, 0.1)
        near(0.5, s.averageLuck!!, 0.02)
        assertTrue(s.faceFrequency[DieType.D6]!!.values.all { it in 850..1150 })
        val adv = HistoryStats.from(List(10) { roller.roll(pool("2d20kh1"), 0L) })
        assertEquals(20, adv.diceCount(DieType.D20))
    }
}
