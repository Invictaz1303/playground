package th.lotto.core

/**
 * Checks ticket numbers against a draw. Stateless.
 *
 * NEAR_FIRST edge case (decision): the checker never computes the neighbours itself, it compares against
 * [DrawResult.nearFirst] exactly as published. The parsers derive the two neighbours (first-1, first+1, wrapping
 * 000000 <-> 999999) only when a source omits them. So if the first prize is 000000 and the source publishes
 * 999999 and 000001, ticket 999999 wins NEAR_FIRST; if the source publishes something else, the source wins.
 */
object PrizeChecker {

    /**
     * Cleans user/OCR input into a 6-digit ticket number: Thai digits (๐-๙) become ASCII digits,
     * spaces/dashes and other non-digit characters are dropped.
     * Returns null unless exactly 6 digits remain.
     */
    fun normalize(input: String): String? {
        val digits = Digits.toAscii(input).filter { it in '0'..'9' }
        return if (digits.length == 6) digits else null
    }

    /** True when [number] is exactly 6 ASCII digits. */
    fun isValidTicketNumber(number: String): Boolean = Digits.isDigits(number, 6)

    /**
     * All prizes [number] wins in [draw], ordered by [PrizeTier] ordinal.
     * Rules: FIRST..FIFTH and NEAR_FIRST = whole number equals a winning number;
     * FRONT3 = first 3 digits equal a front3 number; BACK3 = last 3 digits equal a back3 number;
     * LAST2 = last 2 digits equal last2. A ticket can win several tiers at once (all are returned;
     * if the same 6-digit number was drawn twice within one tier it still counts once for that tier).
     *
     * @throws IllegalArgumentException when [number] is not exactly 6 ASCII digits.
     */
    fun check(number: String, draw: DrawResult): CheckResult {
        require(isValidTicketNumber(number)) { "Ticket number must be exactly 6 ASCII digits" }
        val hits = ArrayList<PrizeHit>()
        for (tier in PrizeTier.entries) {
            val key = when (tier) {
                PrizeTier.FRONT3 -> number.take(3)
                PrizeTier.BACK3 -> number.takeLast(3)
                PrizeTier.LAST2 -> number.takeLast(2)
                else -> number
            }
            if (draw.numbers(tier).any { it == key }) hits.add(PrizeHit(tier, key, tier.amountBaht))
        }
        return CheckResult(number, draw.date, hits)
    }

    /** [check] for many tickets, same order as [numbers]. */
    fun checkAll(numbers: List<String>, draw: DrawResult): List<CheckResult> = numbers.map { check(it, draw) }
}
