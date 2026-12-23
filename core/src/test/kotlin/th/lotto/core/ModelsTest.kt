package th.lotto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests for the FINAL (already implemented) parts of the contract. */
class ModelsTest {

    @Test
    fun prizeStructureExpectedValueIs48Baht() {
        val totalPayout = PrizeTier.entries.sumOf { it.amountBaht * it.winningTicketsPerDraw }
        assertEquals(48_000_000L, totalPayout)
        assertEquals(
            listOf(1, 2, 5, 10, 50, 100, 2000, 2000, 10000),
            PrizeTier.entries.map { it.winningTicketsPerDraw },
        )
    }

    @Test
    fun drawDateFormatsAndRoundTrips() {
        val d = DrawDate(2025, 12, 16)
        assertEquals("2025-12-16", d.iso)
        assertEquals("16122568", d.rayriffyId)
        assertEquals(2568, d.buddhistYear)
        assertEquals(DrawDate(1970, 1, 1), DrawDate.fromEpochDay(0))
        assertEquals(0L, DrawDate(1970, 1, 1).toEpochDay())
        assertEquals(DrawDate(2025, 12, 30), DrawDate(2026, 1, 1).plusDays(-2))
        assertEquals(DrawDate(2024, 2, 29), DrawDate(2024, 3, 1).plusDays(-1))
        for (day in -800L..40000L step 37) {
            assertEquals(day, DrawDate.fromEpochDay(day).toEpochDay())
        }
        assertTrue(DrawDate(2025, 12, 1) < d)
    }

    @Test
    fun drawDateParseIso() {
        assertEquals(DrawDate(2025, 12, 16), DrawDate.parseIso("2025-12-16"))
        assertEquals(DrawDate(2025, 12, 16), DrawDate.parseIso("2025-12-16T00:00:00"))
        assertEquals(DrawDate(2025, 12, 16), DrawDate.parseIso("2568-12-16"))
        assertNull(DrawDate.parseIso("2025-13-01"))
        assertNull(DrawDate.parseIso("16 ธันวาคม 2568"))
    }

    @Test
    fun drawResultCodecRoundTrip() {
        val draw = sampleDraw()
        assertTrue(draw.isComplete)
        assertEquals(draw, DrawCodec.decode(DrawCodec.encode(draw)))
        assertEquals(listOf(draw), DrawCodec.decodeList(DrawCodec.encodeList(listOf(draw))))
        assertNull(DrawCodec.decodeOrNull("not json"))
        assertEquals(listOf("123", "456"), draw.numbers(PrizeTier.FRONT3))
    }

    @Test
    fun formats() {
        assertEquals("6,000,000 บาท", Formats.baht(6_000_000))
        assertEquals("80", Formats.thousands(80))
        assertEquals("1,000", Formats.thousands(1000))
        assertEquals("1.41%", Formats.percent(0.014121))
        assertEquals("1 ใน 1,000,000", Formats.oneIn(0.000001))
        assertEquals("48.00", Formats.fixed(48.0, 2))
    }

    private fun sampleDraw(): DrawResult {
        fun six(start: Int, n: Int) = (0 until n).map { (start + it * 7919).toString().padStart(6, '0').takeLast(6) }
        return DrawResult(
            date = DrawDate(2025, 12, 16),
            first = "123456",
            nearFirst = listOf("123455", "123457"),
            second = six(200000, 5),
            third = six(300000, 10),
            fourth = six(400000, 50),
            fifth = six(500000, 100),
            front3 = listOf("123", "456"),
            back3 = listOf("789", "012"),
            last2 = "42",
            source = "test",
        )
    }
}
