package th.lotto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryStatsTest {
    private val d1 = TestData.draw(date = DrawDate(2025, 12, 16), front3 = listOf("123", "456"), back3 = listOf("789", "012"), last2 = "56")
    private val d2 = TestData.draw(date = DrawDate(2025, 12, 1), front3 = listOf("123", "999"), back3 = listOf("012", "345"), last2 = "07")
    private val d3 = TestData.draw(date = DrawDate(2025, 11, 16), front3 = listOf("000", "123"), back3 = listOf("012", "789"), last2 = "56")
    private val draws = listOf(d1, d2, d3)

    @Test
    fun last2Frequency() {
        val t = HistoryStats.frequency(draws, StatKind.LAST2)
        assertEquals(StatKind.LAST2, t.kind)
        assertEquals(3, t.drawCount)
        assertEquals(3, t.totalSamples)
        assertEquals(
            listOf(FrequencyEntry("56", 2, DrawDate(2025, 12, 16)), FrequencyEntry("07", 1, DrawDate(2025, 12, 1))),
            t.entries,
        )
        assertEquals(2, t.countOf("56"))
        assertEquals(0, t.countOf("99"))
    }

    @Test
    fun threeDigitFrequenciesSortedByCountThenNumber() {
        val back = HistoryStats.frequency(draws, StatKind.BACK3)
        assertEquals(6, back.totalSamples)
        assertEquals(listOf("012" to 3, "789" to 2, "345" to 1), back.entries.map { it.number to it.count })
        assertEquals(DrawDate(2025, 12, 16), back.entries[0].lastSeen)
        assertEquals(DrawDate(2025, 12, 1), back.entries[2].lastSeen)
        val front = HistoryStats.frequency(draws, StatKind.FRONT3)
        assertEquals(listOf("123" to 3, "000" to 1, "456" to 1, "999" to 1), front.entries.map { it.number to it.count })
    }

    @Test
    fun lastSeenIsTheNewestDateRegardlessOfInputOrder() {
        val t = HistoryStats.frequency(draws.reversed(), StatKind.LAST2)
        assertEquals(DrawDate(2025, 12, 16), t.entries.first { it.number == "56" }.lastSeen)
    }

    @Test
    fun duplicateDrawDatesCountOnce() {
        val t = HistoryStats.frequency(draws + d1 + d2.copy(source = "other"), StatKind.LAST2)
        assertEquals(3, t.drawCount)
        assertEquals(3, t.totalSamples)
        assertEquals(2, t.countOf("56"))
        assertEquals(3, HistoryStats.ticketHistory("123456", draws + draws).drawCount)
    }

    @Test
    fun emptyAndPartialDraws() {
        val empty = HistoryStats.frequency(emptyList(), StatKind.BACK3)
        assertEquals(0, empty.drawCount)
        assertEquals(0, empty.totalSamples)
        assertTrue(empty.entries.isEmpty())
        assertTrue(HistoryStats.top(emptyList(), StatKind.LAST2).isEmpty())
        val partial = DrawResult(date = DrawDate(2025, 10, 16), first = "111111", back3 = listOf("12", "abc", "777"), last2 = "")
        val t = HistoryStats.frequency(listOf(partial), StatKind.BACK3)
        assertEquals(1, t.drawCount)
        assertEquals(listOf("777"), t.entries.map { it.number })
        assertEquals(0, HistoryStats.frequency(listOf(partial), StatKind.LAST2).totalSamples)
        assertEquals(0, HistoryStats.frequency(listOf(partial), StatKind.FRONT3).totalSamples)
    }

    @Test
    fun top() {
        assertEquals(listOf("012", "789"), HistoryStats.top(draws, StatKind.BACK3, 2).map { it.number })
        assertEquals(3, HistoryStats.top(draws, StatKind.BACK3).size)
        assertTrue(HistoryStats.top(draws, StatKind.BACK3, 0).isEmpty())
        assertTrue(HistoryStats.top(draws, StatKind.BACK3, -1).isEmpty())
    }

    @Test
    fun digitFrequency() {
        val last2 = HistoryStats.digitFrequency(draws, StatKind.LAST2)
        assertEquals(2, last2.size)
        assertTrue(last2.all { it.size == 10 })
        // samples: 56, 07, 56
        assertEquals(listOf(1, 0, 0, 0, 0, 2, 0, 0, 0, 0), last2[0])
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 2, 1, 0, 0), last2[1])
        val front = HistoryStats.digitFrequency(draws, StatKind.FRONT3)
        assertEquals(3, front.size)
        // samples: 123, 456, 123, 999, 000, 123
        assertEquals(listOf(1, 3, 0, 0, 1, 0, 0, 0, 0, 1), front[0])
        assertEquals(6, front[2].sum())
        val none = HistoryStats.digitFrequency(emptyList(), StatKind.BACK3)
        assertEquals(3, none.size)
        assertTrue(none.all { row -> row.size == 10 && row.all { it == 0 } })
    }

    @Test
    fun ticketHistory() {
        val h = HistoryStats.ticketHistory("123012", draws)
        assertEquals(TicketHistory("123012", 3, 0, 3, 3), h)
        val h2 = HistoryStats.ticketHistory("999956", draws)
        assertEquals(2, h2.last2Count)
        assertEquals(0, h2.back3Count)
        assertEquals(1, h2.front3Count)
        // a front-3 number at the back does not count
        assertEquals(0, HistoryStats.ticketHistory("000123", draws).back3Count)
        assertEquals(TicketHistory("123456", 0, 0, 0, 0), HistoryStats.ticketHistory("123456", emptyList()))
        assertThrows(IllegalArgumentException::class.java) { HistoryStats.ticketHistory("12345", draws) }
    }

    @Test
    fun disclaimerAndKinds() {
        assertEquals("สถิติย้อนหลัง เพื่อความบันเทิง ไม่ได้เพิ่มโอกาสถูก", HistoryStats.DISCLAIMER_TH)
        assertEquals(listOf(2, 3, 3), StatKind.entries.map { it.digits })
        assertNull(FrequencyEntry("12", 0).lastSeen)
    }
}
