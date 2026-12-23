package th.lotto.core

/** Exact chance of one ticket winning [tier]: [probability] = winningTicketsPerDraw / 1,000,000. */
data class TierOdds(
    val tier: PrizeTier,
    /** Probability in 0..1 that a single ticket wins this tier. */
    val probability: Double,
    /** Contribution to the expected value: probability * tier.amountBaht. */
    val expectedBaht: Double,
)

/** Everything the UI shows about a single ticket. Identical for EVERY ticket number. */
data class OddsSummary(
    val tiers: List<TierOdds>,
    /** P(ticket wins at least one prize), about 0.01412 (1.41%). */
    val anyPrizeProbability: Double,
    /** 48.0 baht. */
    val expectedValueBaht: Double,
    /** 80 baht. */
    val ticketPriceBaht: Int,
    /** expectedValueBaht / ticketPriceBaht = 0.6. */
    val returnRatio: Double,
)

/**
 * Per-ticket probabilities. HONESTY: these values are the same for every ticket number;
 * nothing in this object depends on which number is asked about.
 */
object Odds {
    /** Numbers per draw: 000000-999999. */
    const val TOTAL_NUMBERS: Int = 1_000_000

    /** Official ticket price in baht. */
    const val TICKET_PRICE_BAHT: Int = 80

    /** tier.winningTicketsPerDraw / TOTAL_NUMBERS. */
    fun probability(tier: PrizeTier): Double = tier.winningTicketsPerDraw.toDouble() / TOTAL_NUMBERS

    /** One entry per [PrizeTier] in enum order. */
    fun tierOdds(): List<TierOdds> = PrizeTier.entries.map { tier ->
        // Exact integer arithmetic first, one division last, so the parts add up without rounding drift.
        TierOdds(tier, probability(tier), (tier.amountBaht * tier.winningTicketsPerDraw).toDouble() / TOTAL_NUMBERS)
    }

    /**
     * P(a single ticket wins at least one prize). Must equal
     * CoverageOptimizer.probabilityAtLeastOne(listOf(anyTicket)) (same probability model), about 0.014121.
     */
    fun anyPrizeProbability(): Double = CoverageOptimizer.probabilityAtLeastOne(listOf("000000"))

    /** Sum over tiers of probability * amount = exactly 48.0 baht. */
    fun expectedValueBaht(): Double = PrizeTier.entries.sumOf { it.amountBaht * it.winningTicketsPerDraw }.toDouble() / TOTAL_NUMBERS

    /** Expected value of holding [ticketCount] tickets = 48 * ticketCount, whichever tickets they are. */
    fun expectedValueBaht(ticketCount: Int): Double = expectedValueBaht() * ticketCount.coerceAtLeast(0)

    fun summary(): OddsSummary {
        val ev = expectedValueBaht()
        return OddsSummary(
            tiers = tierOdds(),
            anyPrizeProbability = anyPrizeProbability(),
            expectedValueBaht = ev,
            ticketPriceBaht = TICKET_PRICE_BAHT,
            returnRatio = ev / TICKET_PRICE_BAHT,
        )
    }
}
