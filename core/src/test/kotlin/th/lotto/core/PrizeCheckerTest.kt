package th.lotto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PrizeCheckerTest {
    private val draw = TestData.draw()

    @Test
    fun normalizeAcceptsThaiDigitsAndSeparators() {
        assertEquals("123456", PrizeChecker.normalize("123456"))
        assertEquals("123456", PrizeChecker.normalize("๑๒๓๔๕๖"))
        assertEquals("003456", PrizeChecker.normalize(" 00 34-56 "))
        assertEquals("123456", PrizeChecker.normalize("1๒3๔5๖"))
        assertEquals("123456", PrizeChecker.normalize("เลข 123456"))
    }

    @Test
    fun normalizeRejectsWrongLength() {
        assertNull(PrizeChecker.normalize(""))
        assertNull(PrizeChecker.normalize("12345"))
        assertNull(PrizeChecker.normalize("1234567"))
        assertNull(PrizeChecker.normalize("abcdef"))
    }

    @Test
    fun isValidTicketNumber() {
        assertTrue(PrizeChecker.isValidTicketNumber("000000"))
        assertTrue(PrizeChecker.isValidTicketNumber("999999"))
        assertFalse(PrizeChecker.isValidTicketNumber("12345"))
        assertFalse(PrizeChecker.isValidTicketNumber("1234567"))
        assertFalse(PrizeChecker.isValidTicketNumber("12345a"))
        assertFalse(PrizeChecker.isValidTicketNumber("๑๒๓๔๕๖"))
        assertFalse(PrizeChecker.isValidTicketNumber(" 123456"))
    }

    @Test
    fun firstPrizeTicketAlsoCollectsEveryMatchingEnding() {
        val r = PrizeChecker.check("123456", draw)
        assertEquals(
            listOf(PrizeTier.FIRST, PrizeTier.FRONT3, PrizeTier.BACK3, PrizeTier.LAST2),
            r.hits.map { it.tier },
        )
        assertEquals(listOf("123456", "123", "456", "56"), r.hits.map { it.matchedNumber })
        assertEquals(6_000_000L + 4_000 + 4_000 + 2_000, r.totalBaht)
        assertTrue(r.isWinner)
        assertEquals(draw.date, r.drawDate)
        assertEquals("123456", r.number)
    }

    @Test
    fun nearFirstPrize() {
        val below = PrizeChecker.check("123455", draw)
        assertEquals(listOf(PrizeTier.NEAR_FIRST, PrizeTier.FRONT3), below.hits.map { it.tier })
        assertEquals(104_000L, below.totalBaht)
        val above = PrizeChecker.check("123457", draw)
        assertEquals(listOf(PrizeTier.NEAR_FIRST, PrizeTier.FRONT3), above.hits.map { it.tier })
    }

    @Test
    fun nearFirstWrapsOnlyAsPublished() {
        // Decision: the checker trusts the published neighbours and never derives them.
        val published = TestData.draw(first = "000000", nearFirst = listOf("999999", "000001"))
        assertEquals(listOf(PrizeTier.NEAR_FIRST), PrizeChecker.check("999999", published).hits.map { it.tier })
        assertEquals(listOf(PrizeTier.NEAR_FIRST), PrizeChecker.check("000001", published).hits.map { it.tier })
        assertEquals(PrizeTier.FIRST, PrizeChecker.check("000000", published).hits.first().tier)

        val top = TestData.draw(first = "999999", nearFirst = listOf("999998", "000000"))
        assertEquals(listOf(PrizeTier.NEAR_FIRST), PrizeChecker.check("000000", top).hits.map { it.tier })

        val notPublished = TestData.draw(first = "000000", nearFirst = emptyList())
        assertFalse(PrizeChecker.check("999999", notPublished).isWinner)
    }

    @Test
    fun lowerTiers() {
        assertEquals(listOf(PrizeTier.SECOND), PrizeChecker.check(draw.second[3], draw).hits.map { it.tier })
        assertEquals(200_000L, PrizeChecker.check(draw.second[3], draw).totalBaht)
        assertEquals(80_000L, PrizeChecker.check(draw.third[9], draw).totalBaht)
        assertEquals(40_000L, PrizeChecker.check(draw.fourth[49], draw).totalBaht)
        assertEquals(20_000L, PrizeChecker.check(draw.fifth[0], draw).totalBaht)
    }

    @Test
    fun endingsOnly() {
        assertEquals(listOf(PrizeTier.LAST2), PrizeChecker.check("999956", draw).hits.map { it.tier })
        assertEquals(2_000L, PrizeChecker.check("999956", draw).totalBaht)
        assertEquals(listOf(PrizeTier.BACK3), PrizeChecker.check("999012", draw).hits.map { it.tier })
        assertEquals(listOf(PrizeTier.FRONT3), PrizeChecker.check("456999", draw).hits.map { it.tier })
        // front 3 AND back 3 AND last 2 at once
        val triple = PrizeChecker.check("456456", draw)
        assertEquals(listOf(PrizeTier.FRONT3, PrizeTier.BACK3, PrizeTier.LAST2), triple.hits.map { it.tier })
        assertEquals(10_000L, triple.totalBaht)
        // front-3 numbers must not match at the back and vice versa
        assertFalse(PrizeChecker.check("999123", draw).isWinner)
        assertFalse(PrizeChecker.check("012999", draw).isWinner)
    }

    @Test
    fun loser() {
        val r = PrizeChecker.check("999999", draw)
        assertFalse(r.isWinner)
        assertEquals(0L, r.totalBaht)
        assertTrue(r.hits.isEmpty())
    }

    @Test
    fun sameNumberInTwoTiersWinsBothButOncePerTier() {
        val d = draw.copy(
            second = listOf("777777", "777777", "200001", "200002", "200003"),
            third = listOf("777777") + draw.third.drop(1),
        )
        val r = PrizeChecker.check("777777", d)
        assertEquals(listOf(PrizeTier.SECOND, PrizeTier.THIRD), r.hits.map { it.tier })
        assertEquals(280_000L, r.totalBaht)
    }

    @Test
    fun partialDrawDoesNotCrash() {
        val partial = DrawResult(date = DrawDate(2025, 12, 16), first = "123456", last2 = "56")
        assertEquals(listOf(PrizeTier.FIRST, PrizeTier.LAST2), PrizeChecker.check("123456", partial).hits.map { it.tier })
    }

    @Test
    fun invalidNumberThrows() {
        assertThrows(IllegalArgumentException::class.java) { PrizeChecker.check("12345", draw) }
        assertThrows(IllegalArgumentException::class.java) { PrizeChecker.check("๑๒๓๔๕๖", draw) }
    }

    @Test
    fun checkAllKeepsOrder() {
        val results = PrizeChecker.checkAll(listOf("999999", "123456", "999956"), draw)
        assertEquals(listOf("999999", "123456", "999956"), results.map { it.number })
        assertEquals(listOf(false, true, true), results.map { it.isWinner })
        assertTrue(PrizeChecker.checkAll(emptyList(), draw).isEmpty())
    }

    @Test
    fun exhaustiveCountOfWinningNumbersMatchesTheOdds() {
        // Over all 1,000,000 numbers: payout = 48,000,000 baht exactly; winners match the union of the tiers.
        // Endings chosen so that the 2/3-digit prizes do not contain each other (unlike the default fixture).
        val d = TestData.draw(front3 = listOf("123", "456"), back3 = listOf("789", "012"), last2 = "42")
        var payout = 0L
        var winners = 0
        for (n in 0 until 1_000_000) {
            val r = PrizeChecker.check(n.toString().padStart(6, '0'), d)
            payout += r.totalBaht
            if (r.isWinner) winners++
        }
        assertEquals(48_000_000L, payout)
        // The model says 1.4121% = 14,121; the exact count depends on small overlaps in this particular draw.
        assertTrue("winners=$winners", winners in 14_050..14_200)
    }
}
