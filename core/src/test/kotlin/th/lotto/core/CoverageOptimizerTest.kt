package th.lotto.core

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverageOptimizerTest {
    private val n = 1_000_000.0

    private fun missLower(held: Int): Double {
        var p = 1.0
        for (c in listOf(5, 10, 50, 100)) for (i in 0 until c) p *= (n - held - i) / (n - i)
        return p
    }

    @Test
    fun emptyAndInvalidInput() {
        assertEquals(0.0, CoverageOptimizer.probabilityAtLeastOne(emptyList()), 0.0)
        assertEquals(0.0, CoverageOptimizer.probabilityAtLeastOne(listOf("12345", "abcdef", "")), 0.0)
        val b = CoverageOptimizer.breakdown(emptyList())
        assertEquals(0, b.distinctNumbers)
        assertEquals(0.0, b.pAny, 0.0)
        assertTrue(CoverageOptimizer.bestSet(emptyList(), 3).isEmpty())
        assertTrue(CoverageOptimizer.worstSet(emptyList(), 3).isEmpty())
        assertTrue(CoverageOptimizer.recommendAll(emptyList()).isEmpty())
        assertTrue(CoverageOptimizer.recommendAll(listOf("bad", "1234567")).isEmpty())
        assertTrue(CoverageOptimizer.bestSet(listOf("123456"), 0).isEmpty())
        assertTrue(CoverageOptimizer.bestSet(listOf("123456"), -1).isEmpty())
    }

    @Test
    fun duplicatesAndInvalidAddNothing() {
        val one = CoverageOptimizer.probabilityAtLeastOne(listOf("123456"))
        assertEquals(one, CoverageOptimizer.probabilityAtLeastOne(listOf("123456", "123456", "x", "12345")), 0.0)
        assertEquals(1, CoverageOptimizer.breakdown(listOf("123456", "123456")).distinctNumbers)
    }

    @Test
    fun breakdownOfOneTicket() {
        val b = CoverageOptimizer.breakdown(listOf("123456"))
        assertEquals(1, b.distinctLast2)
        assertEquals(1, b.distinctBack3)
        assertEquals(1, b.distinctFront3)
        assertEquals(0.01, b.pLast2, 1e-12)
        assertEquals(0.002, b.pBack3, 1e-12)
        assertEquals(0.002, b.pFront3, 1e-12)
        assertEquals(1 - (1 - 3 / n) * missLower(1), b.pSixDigit, 1e-12)
        assertEquals(168e-6, b.pSixDigit, 1e-7)
        assertEquals(1 - 0.99 * 0.998 * 0.998 * (1 - b.pSixDigit), b.pAny, 1e-12)
    }

    @Test
    fun breakdownCountsDistinctEndings() {
        // same last 2 (56), different last 3, different first 3
        val b = CoverageOptimizer.breakdown(listOf("123456", "654356", "111156"))
        assertEquals(3, b.distinctNumbers)
        assertEquals(1, b.distinctLast2)
        assertEquals(3, b.distinctBack3)
        assertEquals(3, b.distinctFront3)
        assertEquals(0.01, b.pLast2, 1e-12)
        assertEquals(1 - (997.0 * 996.0) / (1000.0 * 999.0), b.pBack3, 1e-12)
        assertEquals(b.pBack3, b.pFront3, 0.0)
        assertEquals(1 - (1 - 9 / n) * missLower(3), b.pSixDigit, 1e-12)
        assertEquals(1 - (1 - b.pLast2) * (1 - b.pBack3) * (1 - b.pFront3) * (1 - b.pSixDigit), b.pAny, 1e-12)
    }

    @Test
    fun threeDigitFormulaIsExactHypergeometric() {
        // d = 2 covered of 1000, two distinct numbers drawn: P(hit) = 1 - C(998,2)/C(1000,2)
        val b = CoverageOptimizer.breakdown(listOf("111222", "333444"))
        assertEquals(1 - (998.0 * 997.0) / (1000.0 * 999.0), b.pBack3, 1e-12)
        // slightly MORE than the naive 2 * 0.002 minus overlap of independent draws
        assertTrue(b.pBack3 > 0.003996 && b.pBack3 < 0.004)
    }

    @Test
    fun distinctEndingsCoverMoreThanOverlappingOnes() {
        val spread = CoverageOptimizer.probabilityAtLeastOne(listOf("111111", "222222"))
        val sameLast2 = CoverageOptimizer.probabilityAtLeastOne(listOf("111111", "222311"))
        val sameBack3 = CoverageOptimizer.probabilityAtLeastOne(listOf("111111", "222111"))
        val sameFront3 = CoverageOptimizer.probabilityAtLeastOne(listOf("111111", "111222"))
        assertTrue(spread > sameLast2)
        assertTrue(sameLast2 > sameBack3)
        assertTrue(spread > sameFront3)
        val single = Odds.anyPrizeProbability()
        assertTrue(sameBack3 > single)
        // Union bound: two tickets can never be better than twice one ticket.
        assertTrue(spread < 2 * single)
        assertEquals(0.02815, spread, 1e-4)
    }

    @Test
    fun adjacentNumbersShareNearFirstCoverageIncludingWrapAround() {
        val apart = CoverageOptimizer.breakdown(listOf("000001", "000005")).pSixDigit
        val adjacent = CoverageOptimizer.breakdown(listOf("000001", "000002")).pSixDigit
        val wrapped = CoverageOptimizer.breakdown(listOf("000000", "999999")).pSixDigit
        assertEquals(1 - (1 - 6 / n) * missLower(2), apart, 1e-12)
        assertEquals(1 - (1 - 4 / n) * missLower(2), adjacent, 1e-12)
        assertEquals(adjacent, wrapped, 0.0)
        assertTrue(adjacent < apart)
        // two apart: the neighbour in the middle is shared -> 5 covered first-prize outcomes
        assertEquals(1 - (1 - 5 / n) * missLower(2), CoverageOptimizer.breakdown(listOf("000001", "000003")).pSixDigit, 1e-12)
        // edge tickets behave exactly like any other ticket
        assertEquals(
            CoverageOptimizer.breakdown(listOf("500000")).pSixDigit,
            CoverageOptimizer.breakdown(listOf("000000")).pSixDigit,
            0.0,
        )
        assertEquals(
            CoverageOptimizer.breakdown(listOf("500000")).pSixDigit,
            CoverageOptimizer.breakdown(listOf("999999")).pSixDigit,
            0.0,
        )
    }

    @Test
    fun bestAndWorstOnAKnownPanel() {
        val panel = listOf("123456", "993456", "883456", "111111", "222233", "765432")
        assertEquals(listOf("123456"), CoverageOptimizer.bestSet(panel, 1))
        assertEquals(listOf("123456", "111111"), CoverageOptimizer.bestSet(panel, 2))
        assertEquals(listOf("123456", "993456"), CoverageOptimizer.worstSet(panel, 2))
        assertEquals(listOf("123456", "993456", "883456"), CoverageOptimizer.worstSet(panel, 3))
        val best4 = CoverageOptimizer.bestSet(panel, 4)
        assertEquals(listOf("123456", "111111", "222233", "765432"), best4)
        // asking for more than the panel has
        assertEquals(6, CoverageOptimizer.bestSet(panel, 99).size)
        assertEquals(panel.toSet(), CoverageOptimizer.bestSet(panel, 99).toSet())
        assertEquals(panel.toSet(), CoverageOptimizer.worstSet(panel, 99).toSet())
    }

    @Test
    fun recommendReportsSameExpectedValueForBestAndWorst() {
        val panel = listOf("123456", "993456", "883456", "111111", "222233", "765432")
        val r = CoverageOptimizer.recommend(panel, 3)
        assertEquals(3, r.k)
        assertEquals(3, r.best.size)
        assertEquals(3, r.worst.size)
        assertEquals(144.0, r.expectedValueBaht, 0.0)
        assertEquals(240, r.costBaht)
        assertEquals(CoverageOptimizer.probabilityAtLeastOne(r.best), r.bestProbability, 0.0)
        assertEquals(CoverageOptimizer.probabilityAtLeastOne(r.worst), r.worstProbability, 0.0)
        assertTrue(r.bestProbability > r.worstProbability)
        // k beyond the panel: sizes shrink, cost and EV follow the real size
        val all = CoverageOptimizer.recommend(panel, 50)
        assertEquals(6, all.best.size)
        assertEquals(480, all.costBaht)
        assertEquals(288.0, all.expectedValueBaht, 0.0)
        assertEquals(all.bestProbability, all.worstProbability, 0.0)
        val none = CoverageOptimizer.recommend(panel, 0)
        assertTrue(none.best.isEmpty())
        assertEquals(0.0, none.bestProbability, 0.0)
        assertEquals(0, none.costBaht)
    }

    @Test
    fun recommendAllCoversOneToMaxK() {
        val panel = (0 until 25).map { ((it * 104729 + 1234) % 1_000_000).toString().padStart(6, '0') } +
            listOf("bad", "001234")
        val all = CoverageOptimizer.recommendAll(panel)
        assertEquals((1..10).toList(), all.map { it.k })
        for (r in all) assertEquals(r, CoverageOptimizer.recommend(panel, r.k))
        assertEquals(3, CoverageOptimizer.recommendAll(panel, 3).size)
        assertEquals(2, CoverageOptimizer.recommendAll(listOf("111111", "222222", "111111")).size)
        assertEquals(CoverageOptimizer.MAX_K, 10)
    }

    @Test
    fun singleTicketRecommendationIsTheSameForBestAndWorst() {
        val r = CoverageOptimizer.recommend(listOf("555555", "123456", "999999"), 1)
        assertEquals(r.bestProbability, r.worstProbability, 0.0)
        assertEquals(Odds.anyPrizeProbability(), r.bestProbability, 0.0)
    }

    @Test
    fun propertiesOnRandomPanels() {
        val random = Random(20251216L)
        val single = Odds.anyPrizeProbability()
        repeat(40) { round ->
            val size = 3 + random.nextInt(45)
            // Clustered endings make overlaps common, like a real vendor panel with sets.
            val panel = List(size) {
                val front = if (random.nextBoolean()) random.nextInt(1000) else 100 + random.nextInt(3)
                val back = if (random.nextBoolean()) random.nextInt(1000) else 500 + random.nextInt(4)
                (front * 1000 + back).toString().padStart(6, '0')
            }
            val distinct = panel.distinct().size
            val all = CoverageOptimizer.recommendAll(panel)
            assertEquals("round $round", minOf(10, distinct), all.size)
            var previousBest = 0.0
            var previousWorst = 0.0
            for (r in all) {
                assertEquals(r.k, r.best.size)
                assertEquals(r.k, r.worst.size)
                assertEquals(r.k, r.best.distinct().size)
                assertTrue(panel.containsAll(r.best) && panel.containsAll(r.worst))
                assertTrue("best >= worst (round $round k=${r.k})", r.bestProbability >= r.worstProbability)
                assertTrue("best monotone in k", r.bestProbability > previousBest)
                assertTrue("worst monotone in k", r.worstProbability >= previousWorst)
                assertTrue("union bound", r.bestProbability <= r.k * single + 1e-15)
                assertTrue(r.worstProbability >= single - 1e-15)
                assertTrue(r.bestProbability in 0.0..1.0)
                assertEquals(48.0 * r.k, r.expectedValueBaht, 0.0)
                assertEquals(80 * r.k, r.costBaht)
                previousBest = r.bestProbability
                previousWorst = r.worstProbability
            }
        }
    }

    @Test
    fun greedyBestIsNeverWorseThanTakingTheFirstTicketsOfAnOverlappingPanel() {
        // A "set" panel: many tickets share the same number endings.
        val panel = listOf("120045", "340045", "560045", "780045", "900045", "111222", "333444", "555666")
        val r = CoverageOptimizer.recommend(panel, 4)
        val naive = CoverageOptimizer.probabilityAtLeastOne(panel.take(4))
        assertTrue(r.bestProbability > naive)
        assertEquals(naive, r.worstProbability, 0.0)
        assertEquals(4, CoverageOptimizer.breakdown(r.best).distinctLast2)
        assertEquals(1, CoverageOptimizer.breakdown(r.worst).distinctLast2)
    }

    @Test
    fun fullCoverageOfLastTwoDigitsIsCertain() {
        val hundred = (0 until 100).map { (it * 10101 % 1_000_000 / 100 * 100 + it).toString().padStart(6, '0') }
        val b = CoverageOptimizer.breakdown(hundred)
        assertEquals(100, b.distinctLast2)
        assertEquals(1.0, b.pLast2, 0.0)
        assertEquals(1.0, b.pAny, 0.0)
    }

    // ---- search quality (review findings) ----

    private fun combinations(n: Int, k: Int): List<List<Int>> {
        val out = ArrayList<List<Int>>()
        fun go(start: Int, acc: List<Int>) {
            if (acc.size == k) { out.add(acc); return }
            for (i in start until n) go(i + 1, acc + i)
        }
        go(0, emptyList())
        return out
    }

    private fun bruteForce(panel: List<String>, k: Int): Pair<Double, Double> {
        val ps = combinations(panel.size, k).map { c -> CoverageOptimizer.probabilityAtLeastOne(c.map { panel[it] }) }
        return ps.max() to ps.min()
    }

    @Test
    fun firstPanelTicketIsNotForcedIntoTheSets() {
        // Reported cases where a greedy seeded with the first panel ticket was wrong.
        var r = CoverageOptimizer.recommend(listOf("123456", "999956", "123999"), 2)
        assertEquals(listOf("999956", "123999"), r.best)
        assertTrue(r.exhaustive)
        r = CoverageOptimizer.recommend(listOf("123456", "777788", "999988"), 2)
        assertEquals(listOf("777788", "999988"), r.worst)
        assertTrue(r.bestProbability > r.worstProbability)
        assertEquals(0.01823, r.worstProbability, 1e-4)
        r = CoverageOptimizer.recommend(listOf("111111", "222233", "555533"), 2)
        assertEquals(listOf("222233", "555533"), r.worst)
        r = CoverageOptimizer.recommend(listOf("222444", "222544", "333544", "222555", "111544"), 2)
        assertEquals(0.02815, r.bestProbability, 1e-4)
        // The same panels through the heuristic path.
        for (panel in listOf(
            listOf("123456", "999956", "123999"),
            listOf("123456", "777788", "999988"),
            listOf("111111", "222233", "555533"),
            listOf("222444", "222544", "333544", "222555", "111544"),
        )) {
            val exact = CoverageOptimizer.recommendAll(panel)
            val heuristic = CoverageOptimizer.recommendAll(panel, CoverageOptimizer.MAX_K, 0L)
            for ((e, h) in exact.zip(heuristic)) {
                assertTrue(!h.exhaustive)
                assertEquals(e.bestProbability, h.bestProbability, 0.0)
                assertEquals(e.worstProbability, h.worstProbability, 0.0)
            }
        }
    }

    @Test
    fun exhaustiveSearchMatchesBruteForceAndHeuristicStaysClose() {
        val random = Random(42L)
        var cases = 0
        var bestMisses = 0
        var worstMisses = 0
        repeat(300) {
            val size = 6 + random.nextInt(5)
            val panel = List(size) {
                val front = if (random.nextInt(3) == 0) random.nextInt(1000) else 100 + random.nextInt(3)
                val back = if (random.nextInt(3) == 0) random.nextInt(1000) else 500 + random.nextInt(4) * 100 + random.nextInt(2)
                (front * 1000 + back).toString().padStart(6, '0')
            }.distinct()
            val exact = CoverageOptimizer.recommendAll(panel, 5)
            val heuristic = CoverageOptimizer.recommendAll(panel, 5, 0L)
            for (k in 2..minOf(5, panel.size)) {
                val (max, min) = bruteForce(panel, k)
                val e = exact[k - 1]
                assertTrue(e.exhaustive)
                assertEquals(max, e.bestProbability, 0.0)
                assertEquals(min, e.worstProbability, 0.0)
                val h = heuristic[k - 1]
                assertTrue(h.bestProbability <= max && h.worstProbability >= min)
                assertTrue(h.bestProbability >= h.worstProbability)
                cases++
                if (h.bestProbability < max) bestMisses++
                if (h.worstProbability > min) worstMisses++
            }
        }
        println("heuristic vs brute force: cases=$cases bestMisses=$bestMisses worstMisses=$worstMisses")
        assertTrue("best misses $bestMisses of $cases", bestMisses * 100 <= cases)
        assertTrue("worst misses $worstMisses of $cases", worstMisses * 20 <= cases)
    }

    @Test
    fun largePanelUsesHeuristicAndFinishesQuickly() {
        val random = Random(7L)
        val panel = List(300) {
            val front = if (random.nextBoolean()) random.nextInt(1000) else 100 + random.nextInt(5)
            val back = if (random.nextBoolean()) random.nextInt(1000) else 500 + random.nextInt(6)
            (front * 1000 + back).toString().padStart(6, '0')
        }
        val started = System.nanoTime()
        val all = CoverageOptimizer.recommendAll(panel)
        val millis = (System.nanoTime() - started) / 1_000_000
        println("300-ticket panel solved in $millis ms")
        assertEquals(10, all.size)
        assertTrue(all[0].exhaustive && all[1].exhaustive)
        assertTrue(!all[9].exhaustive)
        assertTrue(millis < 20_000)
    }
}
