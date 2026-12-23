package th.lotto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OddsTest {
    @Test
    fun tierProbabilities() {
        assertEquals(1e-6, Odds.probability(PrizeTier.FIRST), 0.0)
        assertEquals(2e-6, Odds.probability(PrizeTier.NEAR_FIRST), 1e-18)
        assertEquals(5e-6, Odds.probability(PrizeTier.SECOND), 1e-18)
        assertEquals(1e-5, Odds.probability(PrizeTier.THIRD), 1e-18)
        assertEquals(5e-5, Odds.probability(PrizeTier.FOURTH), 1e-18)
        assertEquals(1e-4, Odds.probability(PrizeTier.FIFTH), 1e-18)
        assertEquals(0.002, Odds.probability(PrizeTier.FRONT3), 1e-15)
        assertEquals(0.002, Odds.probability(PrizeTier.BACK3), 1e-15)
        assertEquals(0.01, Odds.probability(PrizeTier.LAST2), 1e-15)
    }

    @Test
    fun expectedValueIsExactly48Baht() {
        assertEquals(48.0, Odds.expectedValueBaht(), 0.0)
        assertEquals(240.0, Odds.expectedValueBaht(5), 0.0)
        assertEquals(0.0, Odds.expectedValueBaht(0), 0.0)
        assertEquals(0.0, Odds.expectedValueBaht(-3), 0.0)
    }

    @Test
    fun tierOddsInEnumOrderAndAddUp() {
        val tiers = Odds.tierOdds()
        assertEquals(PrizeTier.entries.toList(), tiers.map { it.tier })
        assertEquals(48.0, tiers.sumOf { it.expectedBaht }, 1e-9)
        assertEquals(6.0, tiers[0].expectedBaht, 0.0)
        assertEquals(20.0, tiers.first { it.tier == PrizeTier.LAST2 }.expectedBaht, 0.0)
        for (t in tiers) assertEquals(Odds.probability(t.tier), t.probability, 0.0)
    }

    @Test
    fun anyPrizeProbabilityMatchesClosedFormAndOptimizer() {
        val closed = 1.0 - 0.99 * 0.998 * 0.998 *
            (1 - 3e-6) * (1 - 5e-6) * (1 - 1e-5) * (1 - 5e-5) * (1 - 1e-4)
        val p = Odds.anyPrizeProbability()
        assertEquals(closed, p, 1e-12)
        assertEquals(0.014121, p, 1e-6)
        // HONESTY: identical for every ticket number.
        for (ticket in listOf("000000", "999999", "123456", "500000", "000001", "777777")) {
            assertEquals(p, CoverageOptimizer.probabilityAtLeastOne(listOf(ticket)), 0.0)
        }
        // Slightly below the naive sum of tier probabilities because a ticket can win several at once.
        assertTrue(p < Odds.tierOdds().sumOf { it.probability })
    }

    @Test
    fun summary() {
        val s = Odds.summary()
        assertEquals(80, s.ticketPriceBaht)
        assertEquals(48.0, s.expectedValueBaht, 0.0)
        assertEquals(0.6, s.returnRatio, 1e-12)
        assertEquals(Odds.anyPrizeProbability(), s.anyPrizeProbability, 0.0)
        assertEquals(9, s.tiers.size)
        assertEquals("1.41%", Formats.percent(s.anyPrizeProbability))
        assertEquals(1_000_000, Odds.TOTAL_NUMBERS)
        assertEquals(80, Odds.TICKET_PRICE_BAHT)
    }
}
