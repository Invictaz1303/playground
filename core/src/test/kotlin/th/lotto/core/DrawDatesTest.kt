package th.lotto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawDatesTest {
    @Test
    fun candidatesNewestFirst() {
        assertEquals(
            listOf(DrawDate(2025, 12, 16), DrawDate(2025, 12, 1), DrawDate(2025, 11, 16)),
            DrawDates.candidates(DrawDate(2025, 12, 23), 3),
        )
        assertEquals(listOf(DrawDate(2025, 12, 16)), DrawDates.candidates(DrawDate(2025, 12, 16), 1))
        assertEquals(listOf(DrawDate(2025, 12, 1)), DrawDates.candidates(DrawDate(2025, 12, 15), 1))
        assertEquals(listOf(DrawDate(2025, 12, 1)), DrawDates.candidates(DrawDate(2025, 12, 1), 1))
        assertEquals(listOf(DrawDate(2025, 12, 16)), DrawDates.candidates(DrawDate(2025, 12, 31), 1))
    }

    @Test
    fun candidatesCrossYears() {
        assertEquals(
            listOf(DrawDate(2026, 1, 1), DrawDate(2025, 12, 16), DrawDate(2025, 12, 1)),
            DrawDates.candidates(DrawDate(2026, 1, 5), 3),
        )
        val many = DrawDates.candidates(DrawDate(2026, 12, 23), 48)
        assertEquals(48, many.size)
        assertEquals(DrawDate(2025, 1, 1), many.last())
        assertTrue(many.all { DrawDates.isNominal(it) })
        assertEquals(many.sortedDescending(), many)
        assertEquals(48, many.toSet().size)
    }

    @Test
    fun nextNominalIsStrictlyAfter() {
        assertEquals(DrawDate(2025, 12, 16), DrawDates.nextNominal(DrawDate(2025, 12, 1)))
        assertEquals(DrawDate(2025, 12, 16), DrawDates.nextNominal(DrawDate(2025, 12, 15)))
        assertEquals(DrawDate(2026, 1, 1), DrawDates.nextNominal(DrawDate(2025, 12, 16)))
        assertEquals(DrawDate(2025, 3, 1), DrawDates.nextNominal(DrawDate(2025, 2, 28)))
        for (day in listOf(1, 7, 15, 16, 20, 31)) {
            val date = DrawDate(2026, 7, day)
            val next = DrawDates.nextNominal(date)
            assertTrue(next > date)
            assertTrue(DrawDates.isNominal(next))
            assertEquals(DrawDates.candidates(date, 1).first(), DrawDates.candidates(next, 2)[1])
        }
    }

    @Test
    fun drawMovedBeforeNewYearIsReachableOnThe30thAnd31st() {
        // The 1 Jan draw is usually held on 30 Dec. candidates() alone cannot reach it before 1 Jan...
        for (day in listOf(30, 31)) {
            val today = DrawDate(2026, 12, day)
            assertEquals(DrawDate(2026, 12, 16), DrawDates.candidates(today, 1).first())
            // ...but the next nominal date's alternates that are not in the future do.
            val next = DrawDates.nextNominal(today)
            assertEquals(DrawDate(2027, 1, 1), next)
            val reachable = DrawDates.alternates(next).filter { it <= today }
            assertTrue(DrawDate(2026, 12, 30) in reachable)
            assertFalse(reachable.any { it > today })
        }
    }

    @Test
    fun candidatesEmpty() {
        assertTrue(DrawDates.candidates(DrawDate(2025, 12, 23), 0).isEmpty())
        assertTrue(DrawDates.candidates(DrawDate(2025, 12, 23), -2).isEmpty())
    }

    @Test
    fun previousNominal() {
        assertEquals(DrawDate(2025, 12, 1), DrawDates.previousNominal(DrawDate(2025, 12, 16)))
        assertEquals(DrawDate(2025, 11, 16), DrawDates.previousNominal(DrawDate(2025, 12, 1)))
        assertEquals(DrawDate(2025, 12, 16), DrawDates.previousNominal(DrawDate(2026, 1, 1)))
        assertEquals(DrawDate(2025, 12, 16), DrawDates.previousNominal(DrawDate(2025, 12, 17)))
        assertEquals(DrawDate(2025, 12, 16), DrawDates.previousNominal(DrawDate(2025, 12, 30)))
        assertEquals(DrawDate(2025, 12, 1), DrawDates.previousNominal(DrawDate(2025, 12, 2)))
    }

    @Test
    fun isNominal() {
        assertTrue(DrawDates.isNominal(DrawDate(2025, 12, 1)))
        assertTrue(DrawDates.isNominal(DrawDate(2025, 12, 16)))
        assertFalse(DrawDates.isNominal(DrawDate(2025, 12, 30)))
        assertFalse(DrawDates.isNominal(DrawDate(2025, 5, 2)))
    }

    @Test
    fun alternates() {
        assertEquals(
            listOf(DrawDate(2025, 12, 30), DrawDate(2025, 12, 31), DrawDate(2026, 1, 2)),
            DrawDates.alternates(DrawDate(2026, 1, 1)),
        )
        assertEquals(listOf(DrawDate(2025, 1, 17)), DrawDates.alternates(DrawDate(2025, 1, 16)))
        assertEquals(listOf(DrawDate(2025, 5, 2)), DrawDates.alternates(DrawDate(2025, 5, 1)))
        assertEquals(
            listOf(DrawDate(2025, 12, 17), DrawDate(2025, 12, 15)),
            DrawDates.alternates(DrawDate(2025, 12, 16)),
        )
        assertEquals(
            listOf(DrawDate(2025, 3, 2), DrawDate(2025, 2, 28)),
            DrawDates.alternates(DrawDate(2025, 3, 1)),
        )
        assertEquals(
            listOf(DrawDate(2024, 3, 2), DrawDate(2024, 2, 29)),
            DrawDates.alternates(DrawDate(2024, 3, 1)),
        )
    }

    @Test
    fun alternatesNeverContainTheNominalDate() {
        for (date in DrawDates.candidates(DrawDate(2026, 12, 23), 60)) {
            val alternates = DrawDates.alternates(date)
            assertTrue(alternates.isNotEmpty())
            assertFalse(date in alternates)
            assertEquals(alternates.size, alternates.toSet().size)
        }
    }
}
